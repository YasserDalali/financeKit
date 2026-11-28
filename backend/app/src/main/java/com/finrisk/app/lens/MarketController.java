package com.finrisk.app.lens;

import com.finrisk.api.model.*;
import com.finrisk.api.web.FundamentalsApi;
import com.finrisk.api.web.MacroApi;
import com.finrisk.api.web.MarketApi;
import com.finrisk.marketdata.*;
import com.finrisk.marketdata.FundamentalsData.Statement;
import com.finrisk.marketdata.PriceData.Close;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

import static com.finrisk.app.lens.Lens.*;

/** Symbol-scoped market data, fundamentals and macro series. Pure mapping from the data ports to the spec. */
@RestController
public class MarketController implements MarketApi, FundamentalsApi, MacroApi {
    private final PriceData prices;
    private final ReferenceData reference;
    private final FundamentalsData fundamentals;
    private final MacroData macro;

    public MarketController(PriceData prices, ReferenceData reference, FundamentalsData fundamentals, MacroData macro) {
        this.prices = prices;
        this.reference = reference;
        this.fundamentals = fundamentals;
        this.macro = macro;
    }

    // ---- market ---------------------------------------------------------------------------------------------------------

    @Override
    public ResponseEntity<PriceSeriesResponse> getPrices(String symbol, LocalDate from, LocalDate to) {
        var s = need(prices.daily(symbol, from == null ? LocalDate.now().minusYears(1) : from, to), "prices for " + symbol);
        return ResponseEntity.ok(new PriceSeriesResponse().symbol(SymbolPolicy.normalize(symbol)).freshness(fresh(s))
                .points(s.value().stream().map(c -> new PricePointDto().date(c.date()).close(c.value())).toList()));
    }

    @Override
    public ResponseEntity<ProfileResponse> getProfile(String symbol) {
        var s = need(reference.profile(symbol), "a profile for " + symbol);
        var p = s.value();
        return ResponseEntity.ok(new ProfileResponse().symbol(p.symbol()).name(p.name()).sector(Sector.fromValue(p.sector()))
                .type(SecurityType.fromValue(p.type())).industry(p.industry()).domicile(p.domicile()).freshness(fresh(s))
                .logoUrl(reference.logo(symbol).map(l -> l.value().isBlank() ? null : java.net.URI.create(l.value())).orElse(null)));
    }

    @Override
    public ResponseEntity<PeersResponse> getPeers(String symbol, Integer limit) {
        var s = need(reference.peers(symbol, limit), "peers for " + symbol);
        return ResponseEntity.ok(new PeersResponse().symbol(SymbolPolicy.normalize(symbol)).freshness(fresh(s))
                .peers(s.value().stream().map(p -> new PeerDto().symbol(p.symbol()).companyName(p.companyName())).toList()));
    }

    @Override
    public ResponseEntity<FundHoldingsResponse> getFundHoldings(String symbol) {
        var s = need(reference.holdings(symbol), "holdings for " + symbol);
        var h = s.value();
        return ResponseEntity.ok(new FundHoldingsResponse().fund(h.fund()).asOf(h.asOf()).coverage(h.coverage()).freshness(fresh(s))
                .holdings(h.holdings().stream().map(x -> new HoldingWeight().symbol(x.symbol()).name(x.name()).weight(x.weight())).toList()));
    }

    /** No expense-ratio source exists in the waterfall yet, so expenseRatio and style stay null by design. */
    @Override
    public ResponseEntity<FundProfileResponse> getFundProfile(String symbol) {
        var p = need(reference.profile(symbol), "a profile for " + symbol);
        var holdings = reference.holdings(symbol);
        FundProfileResponse r = new FundProfileResponse().symbol(p.value().symbol()).name(p.value().name()).freshness(fresh(p));
        holdings.ifPresent(h -> r.holdingsCount(h.value().holdings().size()).holdingsAsOf(h.value().asOf()));
        return ResponseEntity.ok(r);
    }

    /** Month-end price over trailing-twelve-month EPS: the last four quarters filed by that month (latest annual EPS as fallback). */
    @Override
    public ResponseEntity<PeHistoryResponse> getPeHistory(String symbol) {
        var px = need(prices.daily(symbol, LocalDate.now().minusYears(10), null), "prices for " + symbol);
        List<Statement> quarters = fundamentals.statements(symbol, "QUARTER", 12).map(Sourced::value).orElse(List.of());
        List<Statement> annual = fundamentals.statements(symbol, "ANNUAL", 12).map(Sourced::value).orElse(List.of());
        Map<YearMonth, Close> monthEnd = new TreeMap<>();
        px.value().forEach(c -> monthEnd.put(YearMonth.from(c.date()), c));
        List<PePoint> points = new ArrayList<>();
        monthEnd.values().forEach(c -> {
            Double eps = ttm(quarters, c.date());
            if (eps == null) eps = annual.stream().filter(st -> st.filed() != null && !st.filed().isAfter(c.date()) && st.items().containsKey("EPS_DILUTED"))
                    .max(Comparator.comparing(Statement::periodEnd)).map(st -> st.items().get("EPS_DILUTED")).orElse(null);
            Double e = eps;
            points.add(new PePoint().date(c.date()).price(c.value()).epsTtm(e).pe(e == null || e <= 0 ? null : c.value() / e));
        });
        return ResponseEntity.ok(new PeHistoryResponse().symbol(SymbolPolicy.normalize(symbol)).points(points).freshness(fresh(px)));
    }

    /** Sum of diluted EPS over the four latest quarters filed by the date, when they span about a year. */
    static Double ttm(List<Statement> quarters, LocalDate at) {
        List<Statement> known = quarters.stream().filter(q -> q.filed() != null && !q.filed().isAfter(at) && q.items().containsKey("EPS_DILUTED"))
                .sorted(Comparator.comparing(Statement::periodEnd).reversed()).limit(4).toList();
        if (known.size() < 4 || java.time.temporal.ChronoUnit.DAYS.between(known.get(3).periodEnd(), known.get(0).periodEnd()) > 300) return null;
        return known.stream().mapToDouble(q -> q.items().get("EPS_DILUTED")).sum();
    }

    @Override
    public ResponseEntity<RateSeriesResponse> getRiskFreeRates(Tenor tenorParam, LocalDate from, LocalDate to) {
        Tenor tenor = tenorParam == null ? Tenor.M3 : tenorParam; // spec default; the generator drops defaults on $ref enums
        var s = need(prices.riskFree(tenor.getValue(), from == null ? LocalDate.now().minusYears(1) : from, to), "risk-free rates");
        return ResponseEntity.ok(new RateSeriesResponse().tenor(tenor).freshness(fresh(s))
                .points(s.value().stream().map(c -> new RatePointDto().date(c.date()).rate(c.value())).toList()));
    }

    // ---- fundamentals ---------------------------------------------------------------------------------------------------

    @Override
    public ResponseEntity<StatementsResponse> getStatements(String symbol, PeriodType periodParam, Integer years) {
        PeriodType period = periodParam == null ? PeriodType.ANNUAL : periodParam; // spec default
        var s = need(fundamentals.statements(symbol, period.getValue(), years), "statements for " + symbol);
        return ResponseEntity.ok(new StatementsResponse().symbol(SymbolPolicy.normalize(symbol)).periodType(period).freshness(fresh(s))
                .statements(s.value().stream().map(st -> new StatementDto().periodEnd(st.periodEnd()).periodType(PeriodType.fromValue(st.periodType()))
                        .filed(st.filed()).items(new LinkedHashMap<>(st.items()))).toList()));
    }

    /** Ratios from the latest annual statement and the latest close. Missing inputs leave the ratio null and add a notice. */
    @Override
    public ResponseEntity<RatiosResponse> getRatios(String symbol) {
        var st = need(fundamentals.statements(symbol, "ANNUAL", 1), "statements for " + symbol);
        Map<String, Double> i = st.value().get(0).items();
        var px = prices.daily(symbol, LocalDate.now().minusDays(10), null);
        Double price = px.filter(p -> !p.value().isEmpty()).map(p -> p.value().get(p.value().size() - 1).value()).orElse(null);
        Double rev = i.get("REVENUE"), ni = i.get("NET_INCOME"), oi = i.get("OPERATING_INCOME"), shares = i.get("SHARES_DILUTED");
        Double debt = i.getOrDefault("TOTAL_DEBT", 0.0), cash = i.getOrDefault("CASH", 0.0);
        Double fcf = i.get("OPERATING_CASH_FLOW") == null || i.get("CAPEX") == null ? null : i.get("OPERATING_CASH_FLOW") - i.get("CAPEX");
        Double mcap = price == null || shares == null ? null : price * shares;
        Double ebitda = oi == null || i.get("DEPRECIATION") == null ? null : oi + i.get("DEPRECIATION");
        Double eps = i.get("EPS_DILUTED");
        RatiosResponse r = new RatiosResponse().symbol(SymbolPolicy.normalize(symbol)).asOf(st.value().get(0).periodEnd()).freshness(fresh(st))
                .grossMargin(ratio(i.get("GROSS_PROFIT"), rev)).operatingMargin(ratio(oi, rev)).netMargin(ratio(ni, rev))
                .roe(ratio(ni, i.get("EQUITY"))).roa(ratio(ni, i.get("TOTAL_ASSETS"))).currentRatio(ratio(i.get("CURRENT_ASSETS"), i.get("CURRENT_LIABILITIES")))
                .debtToEquity(ratio(i.get("TOTAL_DEBT"), i.get("EQUITY"))).fcfMargin(ratio(fcf, rev)).interestCoverage(ratio(oi, i.get("INTEREST_EXPENSE")))
                .peTtm(eps == null || eps <= 0 ? null : ratio(price, eps)).psTtm(ratio(mcap, rev))
                .evToEbitda(mcap == null ? null : ratio(mcap + debt - cash, ebitda));
        List<DataNotice> notices = new ArrayList<>();
        if (px.isEmpty() || px.get().stale()) notices.add(notice(SymbolPolicy.normalize(symbol), "prices", px));
        if (st.stale()) notices.add(notice(SymbolPolicy.normalize(symbol), "statements", Optional.of(st)));
        return ResponseEntity.ok(r.dataNotices(notices));
    }

    // ---- macro ----------------------------------------------------------------------------------------------------------

    @Override
    public ResponseEntity<MacroSeriesResponse> getMacroSeries(MacroSeriesId seriesId, LocalDate from, LocalDate to) {
        var s = need(macro.series(seriesId.getValue()), "the " + seriesId + " series");
        return ResponseEntity.ok(new MacroSeriesResponse().id(seriesId).unit(s.value().unit()).frequency(Frequency.fromValue(s.value().frequency()))
                .freshness(fresh(s)).points(s.value().points().stream().filter(p -> (from == null || !p.date().isBefore(from)) && (to == null || !p.date().isAfter(to)))
                        .map(p -> new ObservationDto().date(p.date()).value(p.value())).toList()));
    }

    @Override
    public ResponseEntity<CountrySeriesResponse> getCountrySeries(String iso3, GlobalIndicator indicator, Integer fromYear, Integer toYear) {
        var s = need(macro.country(iso3, indicator.getValue()), indicator + " for " + iso3);
        return ResponseEntity.ok(new CountrySeriesResponse().indicator(indicator).iso3(iso3.toUpperCase(Locale.ROOT)).freshness(fresh(s))
                .points(s.value().stream().filter(p -> (fromYear == null || p.date().getYear() >= fromYear) && (toYear == null || p.date().getYear() <= toYear))
                        .map(p -> new ObservationDto().date(p.date()).value(p.value())).toList()));
    }

    @Override
    public ResponseEntity<FactorsResponse> getFactors(List<Factor> factors, String from, String to) {
        var s = need(macro.factors(), "factor returns");
        Set<String> wanted = factors == null || factors.isEmpty() ? null : new HashSet<>(factors.stream().map(Factor::getValue).toList());
        return ResponseEntity.ok(new FactorsResponse().freshness(fresh(s)).factors(s.value().stream()
                .filter(f -> wanted == null || wanted.contains(f.factor()))
                .filter(f -> (from == null || YearMonth.from(f.month()).compareTo(YearMonth.parse(from)) >= 0)
                        && (to == null || YearMonth.from(f.month()).compareTo(YearMonth.parse(to)) <= 0))
                .map(f -> new FactorReturnDto().month(YearMonth.from(f.month()).toString()).factor(Factor.fromValue(f.factor())).value(f.value())).toList()));
    }

    @Override
    public ResponseEntity<RecessionsResponse> getRecessions() {
        var s = need(macro.recessions(), "recession dates");
        return ResponseEntity.ok(new RecessionsResponse().freshness(fresh(s))
                .recessions(s.value().stream().map(r -> new DateRangeDto().start(r.start()).end(r.end())).toList()));
    }

    @Override
    public ResponseEntity<TradeFlowsResponse> getTradeFlows(String reporter, String partner, Integer year, String hs) {
        var s = need(macro.trade(reporter.toUpperCase(Locale.ROOT), partner.toUpperCase(Locale.ROOT), year, hs), "trade flows");
        return ResponseEntity.ok(new TradeFlowsResponse().freshness(fresh(s)).flows(s.value().stream()
                .map(f -> new TradeFlowDto().year(f.year()).reporter(f.reporter()).partner(f.partner()).flow(FlowDirection.fromValue(f.flow()))
                        .valueUsd(f.valueUsd()).hsCode(f.hsCode())).toList()));
    }
}
