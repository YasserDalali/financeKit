package com.finrisk.marketdata.store;

import com.finrisk.marketdata.*;
import com.finrisk.marketdata.FundamentalsData.Statement;
import com.finrisk.marketdata.PriceData.Close;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The valuation port (MarketData) answered from the five data ports, so valuation reads the same waterfalls and store
 * as every other lens. Quote and metrics are computed from the latest close and the latest annual statement.
 */
public class PortBackedMarketData implements MarketData {
    private final PriceData prices;
    private final ReferenceData reference;
    private final FundamentalsData fundamentals;

    public PortBackedMarketData(PriceData prices, ReferenceData reference, FundamentalsData fundamentals) {
        this.prices = prices;
        this.reference = reference;
        this.fundamentals = fundamentals;
    }

    @Override
    public List<PricePoint> fetchDailyPrices(String symbol, int days) {
        return prices.daily(symbol, LocalDate.now().minusDays(days), null).map(s -> s.value().stream()
                .map(c -> new PricePoint(c.date(), BigDecimal.valueOf(c.value()))).toList()).orElse(List.of());
    }

    @Override
    public CompanyProfile fetchProfile(String symbol) {
        return reference.profile(symbol).map(s -> new CompanyProfile(s.value().symbol(), s.value().sector(), s.value().industry(), s.value().name()))
                .orElseGet(() -> CompanyProfile.unknown(symbol));
    }

    @Override
    public List<EtfHolding> fetchEtfHoldings(String etfSymbol) {
        return reference.holdings(etfSymbol).map(s -> s.value().holdings().stream()
                .map(h -> new EtfHolding(h.symbol(), h.name(), BigDecimal.valueOf(h.weight()))).toList()).orElse(List.of());
    }

    @Override
    public Optional<Quote> fetchQuote(String symbol) {
        Optional<Double> price = lastClose(symbol);
        if (price.isEmpty()) return Optional.empty();
        Map<String, Double> i = latestAnnual(symbol).map(Statement::items).orElse(Map.of());
        return Optional.of(new Quote(SymbolPolicy.normalize(symbol), dec(price.get()), dec(i.get("SHARES_DILUTED")), dec(i.get("DIVIDENDS_PER_SHARE"))));
    }

    /** FCF = operating cash flow - capex; growth = EPS CAGR over up to 5 fiscal years (null unless both ends are positive). */
    @Override
    public Optional<Fundamentals> fetchFundamentals(String symbol) {
        List<Statement> annual = fundamentals.statements(symbol, "ANNUAL", 6).map(Sourced::value).orElse(List.of());
        if (annual.isEmpty()) return Optional.empty();
        Map<String, Double> i = annual.get(0).items();
        Double ocf = i.get("OPERATING_CASH_FLOW"), capex = i.get("CAPEX");
        Double growth = null;
        Statement oldest = annual.get(annual.size() - 1);
        Double eNow = i.get("EPS_DILUTED"), eThen = oldest.items().get("EPS_DILUTED");
        int years = annual.size() - 1;
        if (years > 0 && eNow != null && eThen != null && eNow > 0 && eThen > 0) growth = Math.pow(eNow / eThen, 1.0 / years) - 1;
        return Optional.of(new Fundamentals(ocf == null || capex == null ? null : dec(ocf - capex), dec(i.get("SHARES_DILUTED")), dec(eNow), dec(growth)));
    }

    @Override
    public Optional<BigDecimal> fetchMetric(String symbol, ValuationMetric metric) {
        Optional<Double> price = lastClose(symbol);
        Optional<Statement> st = latestAnnual(symbol);
        if (price.isEmpty() || st.isEmpty()) return Optional.empty();
        Map<String, Double> i = st.get().items();
        Double shares = i.get("SHARES_DILUTED"), p = price.get();
        Double mcap = shares == null ? null : p * shares;
        Double value = switch (metric) {
            case PE -> positive(i.get("EPS_DILUTED")) ? p / i.get("EPS_DILUTED") : null;
            case PB -> mcap != null && positive(i.get("EQUITY")) ? mcap / i.get("EQUITY") : null;
            case PS -> mcap != null && positive(i.get("REVENUE")) ? mcap / i.get("REVENUE") : null;
            case EV_EBITDA -> {
                Double oi = i.get("OPERATING_INCOME"), dep = i.get("DEPRECIATION");
                yield mcap == null || oi == null || dep == null || oi + dep <= 0 ? null
                        : (mcap + i.getOrDefault("TOTAL_DEBT", 0.0) - i.getOrDefault("CASH", 0.0)) / (oi + dep);
            }
        };
        return Optional.ofNullable(value).map(BigDecimal::valueOf);
    }

    /** Peers of the given ticker (by symbol, not by sector). */
    @Override
    public List<Peer> fetchPeers(String symbol, int limit) {
        return reference.peers(symbol, limit).map(Sourced::value).orElse(List.of());
    }

    private Optional<Double> lastClose(String symbol) {
        return prices.daily(symbol, LocalDate.now().minusDays(10), null).map(Sourced::value).filter(l -> !l.isEmpty())
                .map(l -> l.get(l.size() - 1)).map(Close::value);
    }

    private Optional<Statement> latestAnnual(String symbol) {
        return fundamentals.statements(symbol, "ANNUAL", 1).map(Sourced::value).filter(l -> !l.isEmpty()).map(l -> l.get(0));
    }

    private static boolean positive(Double d) { return d != null && d > 0; }

    private static BigDecimal dec(Double d) { return d == null ? null : BigDecimal.valueOf(d); }
}
