package com.finrisk.marketdata.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.finrisk.marketdata.*;
import com.finrisk.marketdata.sources.*;
import com.finrisk.marketdata.store.Waterfall.Layer;
import com.finrisk.marketdata.store.Waterfall.Policy;
import com.finrisk.marketdata.yahoo.YahooSource;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;

import static java.time.Duration.ofDays;

/**
 * Implements the five data ports with one waterfall per resource. Layer order follows docs/data-sources/waterfall.md,
 * minus the sources not built yet (Alpaca, SEC Form 4 and 13F and N-PORT bulk sets, BEA, IMF, OECD, Shiller).
 */
public class MarketDataService implements PriceData, ReferenceData, FundamentalsData, MacroData, SignalsData {
    private static final int HISTORY_YEARS = 10;
    private static final Policy PRICES = Policy.of(ofDays(1), ofDays(14)), PROFILE = Policy.of(ofDays(90), ofDays(365)),
            PEERS = Policy.of(ofDays(30), ofDays(365)), HOLDINGS = Policy.of(ofDays(30), ofDays(180)), STATEMENTS = Policy.of(ofDays(7), ofDays(365)),
            DAILY = Policy.of(ofDays(1), ofDays(30)), QUARTERLY = Policy.of(ofDays(90), ofDays(180)), RATINGS = Policy.of(ofDays(7), ofDays(90)),
            MACRO = Policy.of(ofDays(30), ofDays(90)), ANNUAL = Policy.of(ofDays(30), ofDays(730)), RARE = Policy.of(ofDays(180), ofDays(3650));

    private final Waterfall w;
    private final SecSource sec;
    private final TiingoSource tiingo;
    private final YahooSource yahoo;
    private final FinnhubSource finnhub;
    private final TreasurySource treasury;
    private final MacroSources macro;
    private final NportSource nport;

    public MarketDataService(Waterfall w, SecSource sec, TiingoSource tiingo, YahooSource yahoo, FinnhubSource finnhub,
                             TreasurySource treasury, MacroSources macro, NportSource nport) {
        this.nport = nport;
        this.w = w;
        this.sec = sec;
        this.tiingo = tiingo;
        this.yahoo = yahoo;
        this.finnhub = finnhub;
        this.treasury = treasury;
        this.macro = macro;
    }

    private static <T> Layer<T> layer(String source, boolean available, Supplier<Optional<T>> call) { return new Layer<>(source, available, call); }

    private static String norm(String symbol) { return SymbolPolicy.normalize(symbol); }

    // ---- prices ------------------------------------------------------------------------------------------------------

    @Override
    public Optional<Sourced<List<Close>>> daily(String symbol, LocalDate from, LocalDate to) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        LocalDate start = LocalDate.now().minusYears(HISTORY_YEARS);
        // ponytail: the whole adjusted window is refetched on refresh; store raw closes + actions if quotas start to bite
        return w.get("prices", s, PRICES, new TypeReference<List<Close>>() {}, List.of(
                layer(TiingoSource.NAME, tiingo.available(), () -> tiingo.daily(s, start)),
                layer("yahoo", true, () -> Optional.of(yahoo.dailyPrices(s, HISTORY_YEARS * 366).stream()
                        .map(p -> new Close(p.date(), p.close().doubleValue())).toList())))
        ).map(r -> slice(r, from, to));
    }

    @Override
    public Optional<Sourced<List<Close>>> riskFree(String tenor, LocalDate from, LocalDate to) {
        int year = LocalDate.now().getYear();
        return w.get("risk_free", tenor, DAILY, new TypeReference<List<Close>>() {}, List.of(
                layer(TreasurySource.NAME, true, () -> treasury.yields(tenor, year - HISTORY_YEARS, year)))
        ).map(r -> slice(r, from, to));
    }

    private static Sourced<List<Close>> slice(Sourced<List<Close>> r, LocalDate from, LocalDate to) {
        List<Close> kept = r.value().stream().filter(c -> (from == null || !c.date().isBefore(from)) && (to == null || !c.date().isAfter(to))).toList();
        return new Sourced<>(kept, r.source(), r.fetchedAt(), r.stale());
    }

    // ---- reference ---------------------------------------------------------------------------------------------------

    @Override
    public Optional<Sourced<Profile>> profile(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("profile", s, PROFILE, new TypeReference<Profile>() {}, List.of(
                layer(SecSource.NAME, true, () -> sec.profile(s)),
                layer("yahoo", true, () -> yahoo.profile(s).filter(p -> !p.isUnknown())
                        .map(p -> new Profile(s, p.companyName(), yahooSector(p.sector()), "STOCK", p.industry(), null)))));
    }

    /** Logos change rarely: fresh for a year, and a stored copy may be served for ten (a stale logo beats none). */
    @Override
    public Optional<Sourced<String>> logo(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("logo", s, Policy.of(ofDays(365), ofDays(3650)), new TypeReference<String>() {}, List.of(
                layer(FinnhubSource.NAME, finnhub.available(), () -> finnhub.logo(s))));
    }

    @Override
    public Optional<Sourced<List<Peer>>> peers(String symbol, int limit) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("peers", s, PEERS, new TypeReference<List<Peer>>() {}, List.of(
                layer(FinnhubSource.NAME, finnhub.available(), () -> finnhub.peers(s, 25)))
        ).map(r -> new Sourced<>(r.value().stream().limit(limit).toList(), r.source(), r.fetchedAt(), r.stale()));
    }

    @Override
    public Optional<Sourced<FundHoldings>> holdings(String fund) {
        if (!SymbolPolicy.isValid(fund)) return Optional.empty();
        String s = norm(fund);
        return w.get("fund_holdings", s, HOLDINGS, new TypeReference<FundHoldings>() {}, List.of(
                layer(NportSource.NAME, true, () -> nport.holdings(s)),
                layer("yahoo", true, () -> {
                    List<Holding> h = yahoo.etfHoldings(s).stream().map(e -> new Holding(e.symbol(), e.name(), e.weight().doubleValue())).toList();
                    return h.isEmpty() ? Optional.empty()
                            : Optional.of(new FundHoldings(s, LocalDate.now(), h.stream().mapToDouble(Holding::weight).sum(), h));
                })));
    }

    // ---- fundamentals --------------------------------------------------------------------------------------------------

    @Override
    public Optional<Sourced<List<Statement>>> statements(String symbol, String periodType, int years) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        int keep = "ANNUAL".equals(periodType) ? years : years * 4;
        return w.get("statements", s + "|" + periodType, STATEMENTS, new TypeReference<List<Statement>>() {}, List.of(
                layer(SecSource.NAME, true, () -> sec.statements(s, periodType)))
        ).map(r -> new Sourced<>(r.value().stream().limit(keep).toList(), r.source(), r.fetchedAt(), r.stale()));
    }

    // ---- macro -----------------------------------------------------------------------------------------------------------

    private static final Map<String, String[]> SERIES_META = Map.of(
            "CPI", new String[]{"index 1982-84=100", "MONTHLY"}, "UNEMPLOYMENT", new String[]{"percent", "MONTHLY"},
            "REAL_GDP", new String[]{"billions of chained 2017 USD", "QUARTERLY"}, "FED_FUNDS", new String[]{"percent", "DAILY"},
            "T10Y", new String[]{"percent", "DAILY"}, "WTI", new String[]{"USD per barrel", "DAILY"}, "BRENT", new String[]{"USD per barrel", "DAILY"},
            "NATGAS", new String[]{"USD per MMBtu", "DAILY"}, "GOLD", new String[]{"USD per troy ounce", "MONTHLY"}, "COPPER", new String[]{"USD per metric ton", "MONTHLY"});

    @Override
    public Optional<Sourced<Series>> series(String id) {
        String[] meta = SERIES_META.get(id);
        if (meta == null) return Optional.empty();
        List<Layer<List<Point>>> layers = new ArrayList<>();
        if (MacroSources.BLS_IDS.containsKey(id)) layers.add(layer(MacroSources.BLS, true, () -> macro.bls(MacroSources.BLS_IDS.get(id))));
        if (id.equals("FED_FUNDS")) layers.add(layer(MacroSources.NYFED, true, macro::fedFunds));
        if (id.equals("T10Y")) layers.add(layer(TreasurySource.NAME, true, () -> {
            int y = LocalDate.now().getYear();
            return treasury.yields("Y10", y - HISTORY_YEARS, y).map(l -> l.stream().map(c -> new Point(c.date(), c.value() * 100)).toList());
        }));
        if (MacroSources.EIA_IDS.containsKey(id)) layers.add(layer(MacroSources.EIA, macro.eia(), () -> macro.eia(MacroSources.EIA_IDS.get(id))));
        Optional<Sourced<List<Point>>> stored = w.get("macro_series", id, MACRO, new TypeReference<List<Point>>() {}, layers);
        if (stored.isEmpty() && MacroSources.FRED_IDS.containsKey(id)) {
            // FRED is the last resort and live only: its terms forbid storing, so it is never cached or served stale.
            stored = w.get("macro_series_fred", id, Policy.LIVE_ONLY, new TypeReference<List<Point>>() {},
                    List.of(layer(MacroSources.FRED, macro.fred(), () -> macro.fred(MacroSources.FRED_IDS.get(id)))));
        }
        return stored.map(r -> new Sourced<>(new Series(id, meta[0], meta[1], r.value()), r.source(), r.fetchedAt(), r.stale()));
    }

    @Override
    public Optional<Sourced<List<Point>>> country(String iso3, String indicator) {
        String code = MacroSources.WB_IDS.get(indicator);
        if (code == null || iso3 == null || !iso3.matches("[A-Za-z]{3}")) return Optional.empty();
        String c = iso3.toUpperCase(Locale.ROOT);
        return w.get("country_series", c + "|" + indicator, ANNUAL, new TypeReference<List<Point>>() {}, List.of(
                layer(MacroSources.WORLD_BANK, true, () -> macro.worldBank(c, code))));
    }

    @Override
    public Optional<Sourced<List<FactorReturn>>> factors() {
        return w.get("factors", "FF3", Policy.of(ofDays(30), ofDays(365)), new TypeReference<List<FactorReturn>>() {}, List.of(
                layer(MacroSources.FRENCH, true, macro::french)));
    }

    @Override
    public Optional<Sourced<List<Range>>> recessions() {
        return w.get("recessions", "US", RARE, new TypeReference<List<Range>>() {}, List.of(
                layer(MacroSources.NBER, true, () -> Optional.of(MacroSources.nber()))));
    }

    @Override
    public Optional<Sourced<List<TradeFlow>>> trade(String reporter, String partner, int year, String hs) {
        String key = reporter + "|" + partner + "|" + year + "|" + (hs == null ? "TOTAL" : hs);
        return w.get("trade_flows", key, ANNUAL, new TypeReference<List<TradeFlow>>() {}, List.of(
                layer(MacroSources.COMTRADE, macro.comtrade(), () -> macro.comtrade(reporter, partner, year, hs))));
    }

    // ---- signals ---------------------------------------------------------------------------------------------------------

    @Override
    public Optional<Sourced<List<InsiderTrade>>> insiders(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("insiders", s, DAILY, new TypeReference<List<InsiderTrade>>() {}, List.of(
                layer(SecSource.NAME, true, () -> sec.insiders(s)),
                layer(FinnhubSource.NAME, finnhub.available(), () -> finnhub.insiders(s))));
    }

    @Override
    public Optional<Sourced<List<Holder>>> institutional(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("institutional", s, QUARTERLY, new TypeReference<List<Holder>>() {}, List.of(
                layer("yahoo", true, () -> {
                    JsonNode r = yahoo.summary(s, "institutionOwnership");
                    if (r == null) return Optional.empty();
                    List<Holder> out = new ArrayList<>();
                    for (JsonNode o : r.path("institutionOwnership").path("ownershipList")) {
                        Double shares = Http.num(o.get("position"));
                        String date = o.path("reportDate").path("fmt").asText("");
                        if (shares == null || date.isEmpty()) continue;
                        out.add(new Holder(o.path("organization").asText(), shares.longValue(), LocalDate.parse(date), Http.num(o.get("value"))));
                    }
                    return Optional.of(out);
                })));
    }

    @Override
    public Optional<Sourced<List<Filing>>> filings(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("filings", s, DAILY, new TypeReference<List<Filing>>() {}, List.of(layer(SecSource.NAME, true, () -> sec.filings(s))));
    }

    @Override
    public Optional<Sourced<List<Trend>>> recommendations(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("ratings", s, RATINGS, new TypeReference<List<Trend>>() {}, List.of(
                layer(FinnhubSource.NAME, finnhub.available(), () -> finnhub.recommendations(s))));
    }

    @Override
    public Optional<Sourced<Earnings>> nextEarnings(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = norm(symbol);
        return w.get("earnings", s, DAILY, new TypeReference<Earnings>() {}, List.of(
                layer(FinnhubSource.NAME, finnhub.available(), () -> finnhub.nextEarnings(s, LocalDate.now()))))
                .filter(e -> !e.value().date().isBefore(LocalDate.now()));
    }

    /** Yahoo sector names to the spec's Sector enum. */
    static String yahooSector(String s) {
        if (s == null) return "UNKNOWN";
        return switch (s) {
            case "Technology" -> "INFORMATION_TECHNOLOGY";
            case "Healthcare" -> "HEALTH_CARE";
            case "Financial Services" -> "FINANCIALS";
            case "Consumer Cyclical" -> "CONSUMER_DISCRETIONARY";
            case "Consumer Defensive" -> "CONSUMER_STAPLES";
            case "Communication Services" -> "COMMUNICATION";
            case "Energy" -> "ENERGY";
            case "Industrials" -> "INDUSTRIALS";
            case "Basic Materials" -> "MATERIALS";
            case "Real Estate" -> "REAL_ESTATE";
            case "Utilities" -> "UTILITIES";
            default -> "UNKNOWN";
        };
    }

    /** Status of each stored resource and each source's availability, for the admin page. */
    public Map<String, Boolean> sourceAvailability() {
        Map<String, Boolean> m = new LinkedHashMap<>();
        m.put(SecSource.NAME, true);
        m.put(TiingoSource.NAME, tiingo.available());
        m.put("yahoo", true);
        m.put(FinnhubSource.NAME, finnhub.available());
        m.put(TreasurySource.NAME, true);
        m.put(MacroSources.BLS, true);
        m.put(MacroSources.NYFED, true);
        m.put(MacroSources.EIA, macro.eia());
        m.put(MacroSources.WORLD_BANK, true);
        m.put(MacroSources.FRENCH, true);
        m.put(MacroSources.COMTRADE, macro.comtrade());
        m.put(MacroSources.FRED, macro.fred());
        return m;
    }

    public static Duration freshFor(String resource) {
        return switch (resource) {
            case "prices", "risk_free", "insiders", "filings", "earnings" -> ofDays(1);
            case "ratings", "statements" -> ofDays(7);
            case "profile" -> ofDays(90);
            case "logo" -> ofDays(365);
            default -> ofDays(30);
        };
    }
}
