package com.finrisk.app.analytics;

import com.finrisk.api.model.*;
import com.finrisk.api.model.Currency;
import com.finrisk.api.web.PortfolioApi;
import com.finrisk.api.web.RiskApi;
import com.finrisk.app.analytics.Analytics.Context;
import com.finrisk.app.analytics.Analytics.Pos;
import com.finrisk.app.lens.Lens;
import com.finrisk.app.portfolio.Ledger;
import com.finrisk.marketdata.MacroData;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.Sourced;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.IntStream;

import static com.finrisk.app.analytics.RiskMath.*;

/** Account portfolio views and the risk lens. Every metric reads the account's positions and the price port only. */
@RestController
public class RiskController implements PortfolioApi, RiskApi {
    static final int LOOKBACK_DAYS = 400; // about one year of trading days after alignment

    private final Ledger ledger;
    private final Analytics analytics;
    private final PriceData prices;
    private final MacroData macro;
    private final JdbcClient db;

    public RiskController(Ledger ledger, Analytics analytics, PriceData prices, MacroData macro, JdbcClient db) {
        this.ledger = ledger;
        this.analytics = analytics;
        this.prices = prices;
        this.macro = macro;
        this.db = db;
    }

    List<Pos> positions(long accountId) {
        ledger.owned(accountId);
        return ledger.positions(accountId).stream().map(p -> new Pos(p.symbol(), p.name(), p.assetType(), p.marketValue())).toList();
    }

    Context context(long accountId) { return analytics.load(positions(accountId), LOOKBACK_DAYS); }

    // ---- portfolio --------------------------------------------------------------------------------------------------

    @Override
    public ResponseEntity<PortfolioResponse> getPortfolio(Long accountId) {
        Ledger.Account a = ledger.owned(accountId);
        List<Holding> holdings = ledger.positions(accountId).stream().map(p -> new Holding().assetId(p.assetId()).symbol(p.symbol()).name(p.name())
                .assetType(AssetType.fromValue(p.assetType())).quantity(p.quantity()).currentPrice(p.currentPrice()).currentValue(p.marketValue())
                .currency(Currency.USD)).toList();
        double value = holdings.stream().mapToDouble(Holding::getCurrentValue).sum(), cash = a.cashBalance().doubleValue();
        return ResponseEntity.ok(new PortfolioResponse().accountId(accountId).currency(Currency.USD).cashBalance(cash).holdings(holdings)
                .totalHoldingsValue(value).totalAccountValue(value + cash).dataNotices(List.of()));
    }

    @Override
    public ResponseEntity<ProfitLossResponse> getProfitLoss(Long accountId) {
        ledger.owned(accountId);
        List<HoldingProfitLoss> rows = ledger.positions(accountId).stream().map(p -> new HoldingProfitLoss().assetId(p.assetId()).symbol(p.symbol())
                .quantity(p.quantity()).netInvested(p.costBasis()).currentValue(p.marketValue()).profitLoss(p.marketValue() - p.costBasis())
                .profitLossPercent(p.costBasis() == 0 ? null : (p.marketValue() - p.costBasis()) / p.costBasis() * 100).currency(Currency.USD)).toList();
        return ResponseEntity.ok(new ProfitLossResponse().accountId(accountId).currency(Currency.USD).holdings(rows)
                .totalProfitLoss(rows.stream().mapToDouble(HoldingProfitLoss::getProfitLoss).sum()).dataNotices(List.of()));
    }

    /**
     * Replays trades over daily closes. ponytail: deposits and withdrawals are not journalled, so past cash is today's cash
     * minus the trade flows that happened after each date; add a cash journal if the history must include deposits.
     */
    @Override
    public ResponseEntity<ValueHistoryResponse> getValueHistory(Long accountId, LocalDate from, LocalDate to) {
        Ledger.Account a = ledger.owned(accountId);
        record Trade(String symbol, String kind, int quantity, double total, OffsetDateTime tradedAt) {}
        List<Trade> trades = db.sql("SELECT a.symbol, t.transaction_type AS kind, t.quantity, t.total_amount AS total, t.transaction_date AS traded_at FROM transactions t JOIN assets a ON a.id = t.asset_id WHERE t.account_id = ? ORDER BY t.transaction_date")
                .param(accountId).query(Trade.class).list();
        List<DataNotice> notices = new ArrayList<>();
        if (trades.isEmpty()) return ResponseEntity.ok(new ValueHistoryResponse().accountId(accountId).currency(Currency.USD).points(List.of()).dataNotices(notices));
        LocalDate start = from != null ? from : trades.get(0).tradedAt().toLocalDate(), end = to != null ? to : LocalDate.now();
        Map<String, NavigableMap<LocalDate, Double>> px = new HashMap<>();
        for (String s : trades.stream().map(Trade::symbol).distinct().toList()) {
            var d = prices.daily(s, start.minusDays(10), end);
            if (d.isEmpty() || d.get().stale()) notices.add(Lens.notice(s, "prices", d));
            NavigableMap<LocalDate, Double> m = new TreeMap<>();
            d.ifPresent(v -> v.value().forEach(c -> m.put(c.date(), c.value())));
            px.put(s, m);
        }
        TreeSet<LocalDate> days = new TreeSet<>();
        px.values().forEach(m -> days.addAll(m.subMap(start, true, end, true).keySet()));
        double cashNow = a.cashBalance().doubleValue();
        List<ValuePoint> points = new ArrayList<>();
        for (LocalDate d : days) {
            Map<String, Integer> qty = new HashMap<>();
            double invested = 0, flowsAfter = 0;
            for (Trade t : trades) {
                boolean done = !t.tradedAt().toLocalDate().isAfter(d);
                int sign = "BUY".equals(t.kind()) ? 1 : -1;
                if (done) { qty.merge(t.symbol(), sign * t.quantity(), Integer::sum); invested += sign * t.total(); }
                else flowsAfter += sign * t.total();
            }
            double holdings = 0;
            for (var e : qty.entrySet()) {
                Map.Entry<LocalDate, Double> c = px.get(e.getKey()).floorEntry(d);
                if (c != null) holdings += e.getValue() * c.getValue();
            }
            double cash = cashNow + flowsAfter;
            points.add(new ValuePoint().date(d).holdingsValue(holdings).cash(cash).totalValue(holdings + cash).netInvested(invested));
        }
        return ResponseEntity.ok(new ValueHistoryResponse().accountId(accountId).currency(Currency.USD).points(points).dataNotices(notices));
    }

    // ---- risk -------------------------------------------------------------------------------------------------------

    /** Score = annualised portfolio volatility mapped to 0-100 (40 % vol or more = 100). */
    @Override
    public ResponseEntity<RiskScoreResponse> getRiskScore(Long accountId) {
        Context c = context(accountId);
        var r = c.returns();
        double vol = r.usable() ? annualVol(r.portfolio()) : 0;
        double score = Math.min(100, vol / 0.40 * 100);
        List<RiskBreakdownItem> items = new ArrayList<>();
        List<Ledger.Position> held = ledger.positions(accountId);
        for (Ledger.Position p : held) {
            int k = r.symbols().indexOf(p.symbol());
            Double v = k < 0 ? null : annualVol(r.series().get(k));
            items.add(new RiskBreakdownItem().assetId(p.assetId()).symbol(p.symbol()).riskLevel(v == null ? RiskLevel.fromValue(p.riskLevel()) : level(v / 0.40 * 100))
                    .weight(c.weight(new Pos(p.symbol(), p.name(), p.assetType(), p.marketValue()))).volatility(v).sampleSize(k < 0 ? 0 : r.series().get(k).length));
        }
        return ResponseEntity.ok(new RiskScoreResponse().accountId(accountId).score(score).level(level(score)).strategy("VOLATILITY")
                .breakdown(items).dataNotices(c.notices()));
    }

    static RiskLevel level(double score) {
        return score < 25 ? RiskLevel.LOW : score < 50 ? RiskLevel.MEDIUM : score < 75 ? RiskLevel.HIGH : RiskLevel.VERY_HIGH;
    }

    @Override
    public ResponseEntity<BetaResponse> getPortfolioBeta(Long accountId) {
        Context c = context(accountId);
        var r = c.returns();
        List<HoldingBeta> rows = new ArrayList<>();
        for (int k = 0; k < r.symbols().size(); k++)
            rows.add(new HoldingBeta().assetId(assetId(accountId, r.symbols().get(k))).symbol(r.symbols().get(k)).beta(beta(r.series().get(k), r.benchmark())).weight(r.weights()[k]));
        return ResponseEntity.ok(new BetaResponse().accountId(accountId).benchmark(Analytics.BENCHMARK).holdings(rows)
                .portfolioBeta(r.usable() ? beta(r.portfolio(), r.benchmark()) : 0).dataNotices(c.notices()));
    }

    private long assetId(long accountId, String symbol) {
        return ledger.positions(accountId).stream().filter(p -> p.symbol().equals(symbol)).findFirst().map(Ledger.Position::assetId).orElse(0L);
    }

    @Override
    public ResponseEntity<SectorExposureResponse> getSectorExposure(Long accountId) {
        List<Pos> pos = positions(accountId);
        double total = pos.stream().mapToDouble(Pos::value).sum();
        Map<String, double[]> value = new TreeMap<>();
        Map<String, List<String>> symbols = new TreeMap<>();
        List<DataNotice> notices = new ArrayList<>();
        for (Pos p : pos) {
            String sector = Analytics.isFund(p) ? "FUND" : sector(p, notices);
            value.computeIfAbsent(sector, k -> new double[1])[0] += p.value();
            symbols.computeIfAbsent(sector, k -> new ArrayList<>()).add(p.symbol());
        }
        List<SectorAllocation> rows = value.entrySet().stream().map(e -> new SectorAllocation().sector(e.getKey()).value(e.getValue()[0])
                .weight(total == 0 ? 0 : e.getValue()[0] / total).symbols(symbols.get(e.getKey()))).toList();
        return ResponseEntity.ok(new SectorExposureResponse().accountId(accountId).sectors(rows).dataNotices(notices));
    }

    private String sector(Pos p, List<DataNotice> notices) {
        var prof = analytics.profile(p.symbol());
        if (prof.isEmpty() || prof.get().stale()) notices.add(Lens.notice(p.symbol(), "profile", prof));
        return prof.map(s -> s.value().sector()).orElse("UNKNOWN");
    }

    /** Score = (1 - HHI) scaled so 10 equal holdings score 90. */
    @Override
    public ResponseEntity<DiversificationResponse> getDiversification(Long accountId) {
        List<Pos> pos = positions(accountId);
        double total = pos.stream().mapToDouble(Pos::value).sum();
        double hhi = pos.stream().mapToDouble(p -> total == 0 ? 0 : Math.pow(p.value() / total, 2)).sum();
        Map<String, Double> byType = new TreeMap<>();
        pos.forEach(p -> byType.merge(p.type(), p.value(), Double::sum));
        List<DataNotice> notices = new ArrayList<>();
        long sectors = pos.stream().filter(p -> !Analytics.isFund(p)).map(p -> sector(p, notices)).distinct().count();
        return ResponseEntity.ok(new DiversificationResponse().accountId(accountId).hhiIndex(hhi).score(pos.isEmpty() ? 0 : (1 - hhi) * 100)
                .holdingCount(pos.size()).sectorCount((int) sectors).assetTypeCount(byType.size()).dataNotices(notices)
                .assetTypeBreakdown(byType.entrySet().stream().map(e -> new AssetTypeAllocation().assetType(e.getKey()).value(e.getValue())
                        .weight(total == 0 ? 0 : e.getValue() / total)).toList()));
    }

    @Override
    public ResponseEntity<CorrelationResponse> getCorrelation(Long accountId) {
        Context c = context(accountId);
        var r = c.returns();
        List<List<Double>> matrix = new ArrayList<>();
        for (double[] a : r.series()) matrix.add(r.series().stream().map(b -> corr(a, b)).toList());
        return ResponseEntity.ok(new CorrelationResponse().accountId(accountId).symbols(r.symbols()).matrix(matrix)
                .averagePairwiseCorrelation(avgCorrelation(r)).dataNotices(c.notices()));
    }

    static Double avgCorrelation(Analytics.Returns r) {
        double s = 0;
        int n = 0;
        for (int i = 0; i < r.series().size(); i++)
            for (int j = i + 1; j < r.series().size(); j++) {
                Double x = corr(r.series().get(i), r.series().get(j));
                if (x != null) { s += x; n++; }
            }
        return n == 0 ? null : s / n;
    }

    @Override
    public ResponseEntity<DrawdownResponse> getDrawdown(Long accountId, LocalDate from, LocalDate to) {
        int days = from == null ? LOOKBACK_DAYS : (int) java.time.temporal.ChronoUnit.DAYS.between(from, LocalDate.now()) + 1;
        Context c = analytics.load(positions(accountId), Math.max(days, 30));
        var r = c.returns();
        double[] dd = drawdowns(r.portfolio());
        List<HoldingDrawdown> rows = new ArrayList<>();
        for (int k = 0; k < r.symbols().size(); k++)
            rows.add(new HoldingDrawdown().assetId(assetId(accountId, r.symbols().get(k))).symbol(r.symbols().get(k)).maxDrawdown(min(drawdowns(r.series().get(k)))));
        List<DrawdownPoint> series = IntStream.range(0, dd.length).mapToObj(i -> new DrawdownPoint().date(r.dates().get(i)).drawdown(dd[i])).toList();
        return ResponseEntity.ok(new DrawdownResponse().accountId(accountId).maxDrawdown(r.usable() ? min(dd) : null)
                .currentDrawdown(r.usable() ? dd[dd.length - 1] : null).holdings(rows).series(series).dataNotices(c.notices()));
    }

    @Override
    public ResponseEntity<AlphaResponse> getAlpha(Long accountId, Double riskFree) {
        Context c = context(accountId);
        var r = c.returns();
        if (!r.usable()) return ResponseEntity.ok(new AlphaResponse().accountId(accountId).beta(0.0).riskFree(riskFree).benchmark(Analytics.BENCHMARK).dataNotices(c.notices()));
        double rp = annualReturn(r.portfolio()), rm = annualReturn(r.benchmark()), b = beta(r.portfolio(), r.benchmark());
        return ResponseEntity.ok(new AlphaResponse().accountId(accountId).portfolioReturn(rp).benchmarkReturn(rm).beta(b).riskFree(riskFree)
                .alpha(rp - (riskFree + b * (rm - riskFree))).benchmark(Analytics.BENCHMARK).dataNotices(c.notices()));
    }

    @Override
    public ResponseEntity<DownsideResponse> getDownside(Long accountId) {
        Context c = context(accountId);
        var r = c.returns();
        DownsideResponse out = new DownsideResponse().accountId(accountId).benchmark(Analytics.BENCHMARK).dataNotices(c.notices());
        if (!r.usable()) return ResponseEntity.ok(out);
        double dd = downsideDeviation(r.portfolio());
        List<Integer> down = IntStream.range(0, r.benchmark().length).filter(i -> r.benchmark()[i] < 0).boxed().toList();
        double[] pd = down.stream().mapToDouble(i -> r.portfolio()[i]).toArray(), bd = down.stream().mapToDouble(i -> r.benchmark()[i]).toArray();
        double worst = Arrays.stream(r.portfolio()).min().orElse(0);
        return ResponseEntity.ok(out.downsideDeviation(dd).sortinoRatio(dd == 0 ? null : annualReturn(r.portfolio()) / dd)
                .downsideBeta(down.size() < 10 ? null : beta(pd, bd)).worstDay(worst));
    }

    @Override
    public ResponseEntity<LookThroughResponse> getEtfLookThrough(Long accountId) {
        List<Pos> pos = positions(accountId);
        Context c = new Context(pos, pos.stream().mapToDouble(Pos::value).sum(), null, new ArrayList<>());
        var lt = analytics.lookThrough(c);
        return ResponseEntity.ok(new LookThroughResponse().accountId(accountId).totalValue(c.total()).exposures(exposures(lt))
                .unresolvedEtfs(lt.unresolved()).dataNotices(c.notices()));
    }

    static List<LookThroughExposure> exposures(Analytics.LookThrough lt) {
        return lt.exposures().values().stream().sorted(Comparator.comparingDouble(Analytics.Exposure::effective).reversed())
                .map(e -> new LookThroughExposure().symbol(e.symbol()).name(e.name()).directWeight(e.direct()).effectiveWeight(e.effective())
                        .viaEtfWeight(e.effective() - e.direct())
                        .sources(e.viaEtf().entrySet().stream().map(s -> new LookThroughSource().etf(s.getKey()).weight(s.getValue())).toList())).toList();
    }

    @Override
    public ResponseEntity<OverlapResponse> getEtfOverlap(Long accountId) {
        List<Pos> pos = positions(accountId);
        Context c = new Context(pos, pos.stream().mapToDouble(Pos::value).sum(), null, new ArrayList<>());
        var lt = analytics.lookThrough(c);
        return ResponseEntity.ok(new OverlapResponse().accountId(accountId).pairs(pairs(lt)).unresolvedEtfs(lt.unresolved()).dataNotices(c.notices()));
    }

    static List<OverlapPair> pairs(Analytics.LookThrough lt) {
        List<String> funds = new ArrayList<>(lt.funds().keySet());
        List<OverlapPair> out = new ArrayList<>();
        for (int i = 0; i < funds.size(); i++)
            for (int j = i + 1; j < funds.size(); j++) {
                List<String> shared = new ArrayList<>();
                double o = Analytics.overlap(lt.funds().get(funds.get(i)), lt.funds().get(funds.get(j)), shared);
                out.add(new OverlapPair().etfA(funds.get(i)).etfB(funds.get(j)).overlap(o).sharedHoldings(shared));
            }
        return out;
    }

    /** Monthly excess returns regressed on the Fama-French three factors. */
    @Override
    public ResponseEntity<FactorExposureResponse> getFactorExposure(Long accountId, Integer months) {
        List<Pos> pos = positions(accountId);
        Context c = analytics.load(pos, months * 31 + 40);
        FactorExposureResponse out = new FactorExposureResponse().accountId(accountId).model("FF3").months(months).factors(List.of()).holdings(List.of());
        var ff = macro.factors();
        if (ff.isEmpty()) c.notices().add(Lens.notice("FF3", "factors", ff));
        if (ff.isEmpty() || !c.returns().usable()) return ResponseEntity.ok(out.dataNotices(c.notices()));
        Map<YearMonth, double[]> f = new TreeMap<>(); // MKT_RF, SMB, HML, RF
        String[] names = {"MKT_RF", "SMB", "HML", "RF"};
        ff.get().value().forEach(x -> f.computeIfAbsent(YearMonth.from(x.month()), k -> new double[4])[Arrays.asList(names).indexOf(x.factor())] = x.value());
        var r = c.returns();
        Map<YearMonth, double[]> monthly = new TreeMap<>(); // per series, compounded
        for (int i = 0; i < r.dates().size(); i++) {
            double[] m = monthly.computeIfAbsent(YearMonth.from(r.dates().get(i)), k -> { double[] a = new double[r.series().size() + 1]; Arrays.fill(a, 1); return a; });
            for (int k = 0; k < r.series().size(); k++) m[k] *= 1 + r.series().get(k)[i];
            m[r.series().size()] *= 1 + r.portfolio()[i];
        }
        List<YearMonth> keys = monthly.keySet().stream().filter(f::containsKey).toList();
        double[][] x = new double[3][keys.size()];
        for (int i = 0; i < keys.size(); i++) for (int j = 0; j < 3; j++) x[j][i] = f.get(keys.get(i))[j];
        java.util.function.IntFunction<double[]> y = k -> keys.stream().mapToDouble(m -> monthly.get(m)[k] - 1 - f.get(m)[3]).toArray();
        double[] fit = ols(y.apply(r.series().size()), x);
        if (fit == null) return ResponseEntity.ok(out.dataNotices(c.notices()));
        List<HoldingFactorLoadings> holdings = new ArrayList<>();
        for (int k = 0; k < r.series().size(); k++) {
            double[] h = ols(y.apply(k), x);
            if (h != null) holdings.add(new HoldingFactorLoadings().symbol(r.symbols().get(k)).weight(r.weights()[k]).loadings(loadings(h)));
        }
        return ResponseEntity.ok(out.months(keys.size()).alpha(fit[0] * 12).rSquared(fit[4]).factors(loadings(fit)).holdings(holdings).dataNotices(c.notices()));
    }

    private static List<FactorLoading> loadings(double[] fit) {
        return List.of(new FactorLoading().factor(Factor.MKT_RF).beta(fit[1]), new FactorLoading().factor(Factor.SMB).beta(fit[2]),
                new FactorLoading().factor(Factor.HML).beta(fit[3]));
    }

    @Override
    public ResponseEntity<GeographyExposureResponse> getGeographyExposure(Long accountId) {
        List<Pos> pos = positions(accountId);
        Context c = new Context(pos, pos.stream().mapToDouble(Pos::value).sum(), null, new ArrayList<>());
        var lt = analytics.lookThrough(c);
        return ResponseEntity.ok(geography(c, lt).accountId(accountId));
    }

    /** Country = SEC business-address domicile, through ETF holdings where known. Unknown stays unknown: never guessed. */
    GeographyExposureResponse geography(Context c, Analytics.LookThrough lt) {
        Map<String, Double> byCountry = new LinkedHashMap<>();
        double unresolved = lt.unresolved().stream().mapToDouble(s -> c.positions().stream().filter(p -> p.symbol().equals(s)).mapToDouble(c::weight).sum()).sum();
        for (Analytics.Exposure e : lt.exposures().values()) {
            String iso = analytics.profile(e.symbol()).map(s -> s.value().domicile()).orElse(null);
            byCountry.merge(iso == null ? "?" : iso, e.effective(), Double::sum);
        }
        List<CountryExposure> countries = byCountry.entrySet().stream().map(x -> {
            boolean known = !x.getKey().equals("?");
            return new CountryExposure().iso3(known ? x.getKey() : null).country(known && x.getKey().equals("USA") ? "United States" : null)
                    .region(known && x.getKey().equals("USA") ? "North America" : null).weight(x.getValue()).value(x.getValue() * c.total());
        }).toList();
        Map<String, Double> regions = new TreeMap<>();
        countries.stream().filter(x -> x.getRegion() != null).forEach(x -> regions.merge(x.getRegion(), x.getWeight(), Double::sum));
        return new GeographyExposureResponse().countries(countries).unresolvedWeight(unresolved).dataNotices(c.notices())
                .regions(regions.entrySet().stream().map(x -> new RegionExposure().region(x.getKey()).weight(x.getValue())).toList());
    }

    /** Bootstrap of historical daily portfolio returns (seeded, so the same account gives the same answer). */
    @Override
    public ResponseEntity<MonteCarloResponse> getMonteCarlo(Long accountId, Integer horizonDays, Integer paths) {
        Context c = context(accountId);
        double start = c.total();
        MonteCarloResponse out = new MonteCarloResponse().accountId(accountId).horizonDays(horizonDays).paths(paths).startValue(start).dataNotices(c.notices());
        if (!c.returns().usable() || start == 0)
            return ResponseEntity.ok(out.bands(List.of()).var95(0.0).cvar95(0.0).probabilityOfLoss(0.0).expectedValue(start));
        return ResponseEntity.ok(monteCarlo(c.returns().portfolio(), start, horizonDays, paths, out));
    }

    static MonteCarloResponse monteCarlo(double[] hist, double start, int horizon, int paths, MonteCarloResponse out) {
        Random rnd = new Random(42);
        int step = Math.max(1, horizon / 20);
        List<Integer> checkpoints = new ArrayList<>();
        for (int d = step; d < horizon; d += step) checkpoints.add(d);
        checkpoints.add(horizon);
        double[][] at = new double[checkpoints.size()][paths];
        for (int p = 0; p < paths; p++) {
            double v = start;
            int ci = 0;
            for (int d = 1; d <= horizon; d++) {
                v *= 1 + hist[rnd.nextInt(hist.length)];
                if (d == checkpoints.get(ci)) at[ci++][p] = v;
            }
        }
        List<MonteCarloBand> bands = new ArrayList<>();
        for (int i = 0; i < checkpoints.size(); i++) {
            double[] s = at[i].clone();
            Arrays.sort(s);
            bands.add(new MonteCarloBand().day(checkpoints.get(i)).p5(q(s, .05)).p25(q(s, .25)).p50(q(s, .5)).p75(q(s, .75)).p95(q(s, .95)));
        }
        double[] end = at[at.length - 1].clone();
        Arrays.sort(end);
        double p5 = q(end, .05);
        double tail = Arrays.stream(end).filter(v -> v <= p5).average().orElse(p5);
        return out.bands(bands).var95(start - p5).cvar95(start - tail).probabilityOfLoss(Arrays.stream(end).filter(v -> v < start).count() / (double) paths)
                .expectedValue(Arrays.stream(end).average().orElse(start));
    }

    private static double q(double[] sorted, double p) { return sorted[(int) Math.min(sorted.length - 1, Math.floor(p * sorted.length))]; }

    /** Share of portfolio variance from each holding: w_i (Σw)_i / σ². */
    @Override
    public ResponseEntity<RiskContributionsResponse> getRiskContributions(Long accountId) {
        Context c = context(accountId);
        return ResponseEntity.ok(new RiskContributionsResponse().accountId(accountId).volatility(c.returns().usable() ? annualVol(c.returns().portfolio()) : 0)
                .contributions(contributions(c.returns())).dataNotices(c.notices()));
    }

    static List<RiskContribution> contributions(Analytics.Returns r) {
        if (!r.usable()) return List.of();
        double var = cov(r.portfolio(), r.portfolio()), sigma = Math.sqrt(var);
        List<RiskContribution> out = new ArrayList<>();
        for (int i = 0; i < r.symbols().size(); i++) {
            double sw = 0;
            for (int j = 0; j < r.symbols().size(); j++) sw += cov(r.series().get(i), r.series().get(j)) * r.weights()[j];
            out.add(new RiskContribution().symbol(r.symbols().get(i)).weight(r.weights()[i]).riskShare(var == 0 ? 0 : r.weights()[i] * sw / var)
                    .marginal(sigma == 0 ? null : sw / sigma * Math.sqrt(YEAR)));
        }
        return out;
    }

    /** Annualised volatility, used by the risk-fit card. */
    public Optional<Double> volatility(Context c) { return c.returns().usable() ? Optional.of(annualVol(c.returns().portfolio())) : Optional.empty(); }
}
