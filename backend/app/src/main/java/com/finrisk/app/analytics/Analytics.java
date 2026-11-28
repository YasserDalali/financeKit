package com.finrisk.app.analytics;

import com.finrisk.api.model.DataNotice;
import com.finrisk.app.lens.Lens;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.PriceData.Close;
import com.finrisk.marketdata.ReferenceData;
import com.finrisk.marketdata.ReferenceData.FundHoldings;
import com.finrisk.marketdata.Sourced;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

/**
 * Loads what the risk metrics need once per request: weights, aligned daily returns and the SPY benchmark.
 * Positions without enough price history drop out of the return-based metrics and appear in dataNotices.
 */
@Component
public class Analytics {
    public static final String BENCHMARK = "SPY";
    private static final int MIN_POINTS = 60;

    private final PriceData prices;
    private final ReferenceData reference;

    public Analytics(PriceData prices, ReferenceData reference) {
        this.prices = prices;
        this.reference = reference;
    }

    /** A position by symbol and value. type is the asset type (STOCK, ETF, BOND, CRYPTO, FUND). */
    public record Pos(String symbol, String name, String type, double value) {}

    /** Aligned returns: symbols kept (with history), their weights renormalised, returns[k][day], benchmark[day], dates. */
    public record Returns(List<String> symbols, double[] weights, List<double[]> series, double[] benchmark, double[] portfolio, List<LocalDate> dates) {
        public boolean usable() { return !symbols.isEmpty() && portfolio.length >= 20; }
    }

    public record Context(List<Pos> positions, double total, Returns returns, List<DataNotice> notices) {
        public double weight(Pos p) { return total == 0 ? 0 : p.value() / total; }
    }

    /** Same positions and window within 3 minutes: reuse the aligned returns (a risk page makes about 10 calls). */
    private final com.github.benmanes.caffeine.cache.Cache<String, Context> recent = com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .maximumSize(500).expireAfterWrite(java.time.Duration.ofMinutes(3)).build();

    public Context load(List<Pos> positions, int lookbackDays) {
        String key = lookbackDays + "|" + positions;
        Context c = recent.get(key, k -> compute(positions, lookbackDays));
        return new Context(c.positions(), c.total(), c.returns(), new ArrayList<>(c.notices())); // callers append notices
    }

    private Context compute(List<Pos> positions, int lookbackDays) {
        double total = positions.stream().mapToDouble(Pos::value).sum();
        List<DataNotice> notices = new ArrayList<>();
        LocalDate from = LocalDate.now().minusDays(lookbackDays);
        Map<String, NavigableMap<LocalDate, Double>> closes = new LinkedHashMap<>();
        for (Pos p : positions) series(p.symbol(), from, notices).ifPresent(m -> closes.put(p.symbol(), m));
        Optional<NavigableMap<LocalDate, Double>> bench = series(BENCHMARK, from, notices);
        if (bench.isEmpty() || closes.isEmpty())
            return new Context(positions, total, new Returns(List.of(), new double[0], List.of(), new double[0], new double[0], List.of()), notices);

        TreeSet<LocalDate> common = new TreeSet<>(bench.get().keySet());
        closes.values().forEach(m -> common.retainAll(m.keySet()));
        List<LocalDate> dates = new ArrayList<>(common);
        List<String> kept = new ArrayList<>();
        List<double[]> series = new ArrayList<>();
        double keptValue = 0;
        for (Pos p : positions) {
            if (!closes.containsKey(p.symbol())) continue;
            kept.add(p.symbol());
            series.add(returns(closes.get(p.symbol()), dates));
            keptValue += p.value();
        }
        double[] w = new double[kept.size()];
        for (int k = 0; k < kept.size(); k++) {
            String s = kept.get(k);
            w[k] = positions.stream().filter(p -> p.symbol().equals(s)).mapToDouble(Pos::value).sum() / keptValue;
        }
        double[] b = returns(bench.get(), dates);
        return new Context(positions, total, new Returns(kept, w, series, b, RiskMath.combine(series, w), dates.subList(Math.min(1, dates.size()), dates.size())), notices);
    }

    private Optional<NavigableMap<LocalDate, Double>> series(String symbol, LocalDate from, List<DataNotice> notices) {
        Optional<Sourced<List<Close>>> s = prices.daily(symbol, from, null);
        if (s.isEmpty() || s.get().value().size() < MIN_POINTS || s.get().stale()) notices.add(Lens.notice(symbol, "prices", s));
        if (s.isEmpty() || s.get().value().size() < MIN_POINTS) return Optional.empty();
        NavigableMap<LocalDate, Double> m = new TreeMap<>();
        s.get().value().forEach(c -> m.put(c.date(), c.value()));
        return Optional.of(m);
    }

    private static double[] returns(NavigableMap<LocalDate, Double> m, List<LocalDate> dates) {
        double[] r = new double[Math.max(0, dates.size() - 1)];
        for (int i = 1; i < dates.size(); i++) r[i - 1] = m.get(dates.get(i)) / m.get(dates.get(i - 1)) - 1;
        return r;
    }

    // ---- look-through ------------------------------------------------------------------------------------------------

    public record Exposure(String symbol, String name, double direct, Map<String, Double> viaEtf) {
        public double effective() { return direct + viaEtf.values().stream().mapToDouble(Double::doubleValue).sum(); }
    }

    public record LookThrough(Map<String, Exposure> exposures, Map<String, FundHoldings> funds, List<String> unresolved) {}

    public static boolean isFund(Pos p) { return "ETF".equals(p.type()) || "FUND".equals(p.type()); }

    public LookThrough lookThrough(Context c) {
        Map<String, Exposure> exp = new LinkedHashMap<>();
        Map<String, FundHoldings> funds = new LinkedHashMap<>();
        List<String> unresolved = new ArrayList<>();
        for (Pos p : c.positions()) {
            double w = c.weight(p);
            if (!isFund(p)) {
                exp.compute(p.symbol(), (k, e) -> e == null ? new Exposure(k, p.name(), w, new LinkedHashMap<>()) : new Exposure(k, e.name(), e.direct() + w, e.viaEtf()));
                continue;
            }
            Optional<Sourced<FundHoldings>> h = reference.holdings(p.symbol());
            if (h.isEmpty()) {
                unresolved.add(p.symbol());
                c.notices().add(Lens.notice(p.symbol(), "fund_holdings", h));
                continue;
            }
            if (h.get().stale()) c.notices().add(Lens.notice(p.symbol(), "fund_holdings", h));
            funds.put(p.symbol(), h.get().value());
            for (ReferenceData.Holding x : h.get().value().holdings()) {
                Exposure e = exp.computeIfAbsent(x.symbol(), k -> new Exposure(k, x.name() == null ? k : x.name(), 0, new LinkedHashMap<>()));
                e.viaEtf().merge(p.symbol(), w * x.weight(), Double::sum);
            }
        }
        return new LookThrough(exp, funds, unresolved);
    }

    /** Overlap of two funds = sum over shared holdings of the smaller weight. */
    public static double overlap(FundHoldings a, FundHoldings b, List<String> shared) {
        Map<String, Double> wa = new HashMap<>();
        a.holdings().forEach(h -> wa.merge(h.symbol(), h.weight(), Double::sum));
        double s = 0;
        for (ReferenceData.Holding h : b.holdings()) {
            Double x = wa.get(h.symbol());
            if (x != null) { s += Math.min(x, h.weight()); shared.add(h.symbol()); }
        }
        return s;
    }

    public Optional<Sourced<ReferenceData.Profile>> profile(String symbol) { return reference.profile(symbol); }
}
