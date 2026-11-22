package com.finrisk.marketdata.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.finrisk.marketdata.FundamentalsData.Statement;
import com.finrisk.marketdata.ReferenceData.Profile;
import com.finrisk.marketdata.SignalsData.Filing;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** SEC EDGAR (public domain): profile from submissions, statements from XBRL companyfacts, filings list. */
public final class SecSource {
    public static final String NAME = "sec";
    private static final String TICKERS = "https://www.sec.gov/files/company_tickers.json";
    private static final String FUND_TICKERS = "https://www.sec.gov/files/company_tickers_mf.json";
    private static final String SUBMISSIONS = "https://data.sec.gov/submissions/CIK%010d.json";
    private static final String FACTS = "https://data.sec.gov/api/xbrl/companyfacts/CIK%010d.json";

    /** LineItem -> us-gaap tags in preference order (companies use different tags for the same line). */
    static final Map<String, List<String>> CONCEPTS = new LinkedHashMap<>();
    static {
        CONCEPTS.put("REVENUE", List.of("RevenueFromContractWithCustomerExcludingAssessedTax", "Revenues", "SalesRevenueNet", "RevenueFromContractWithCustomerIncludingAssessedTax"));
        CONCEPTS.put("GROSS_PROFIT", List.of("GrossProfit"));
        CONCEPTS.put("OPERATING_INCOME", List.of("OperatingIncomeLoss"));
        CONCEPTS.put("NET_INCOME", List.of("NetIncomeLoss", "ProfitLoss"));
        CONCEPTS.put("DEPRECIATION", List.of("DepreciationDepletionAndAmortization", "DepreciationAndAmortization", "DepreciationAmortizationAndAccretionNet"));
        CONCEPTS.put("INTEREST_EXPENSE", List.of("InterestExpense", "InterestExpenseNonoperating"));
        CONCEPTS.put("OPERATING_CASH_FLOW", List.of("NetCashProvidedByUsedInOperatingActivities"));
        CONCEPTS.put("CAPEX", List.of("PaymentsToAcquirePropertyPlantAndEquipment", "PaymentsToAcquireProductiveAssets"));
        CONCEPTS.put("TOTAL_ASSETS", List.of("Assets"));
        CONCEPTS.put("TOTAL_LIABILITIES", List.of("Liabilities"));
        CONCEPTS.put("EQUITY", List.of("StockholdersEquity", "StockholdersEquityIncludingPortionAttributableToNoncontrollingInterest"));
        CONCEPTS.put("CASH", List.of("CashAndCashEquivalentsAtCarryingValue", "CashCashEquivalentsRestrictedCashAndRestrictedCashEquivalents"));
        CONCEPTS.put("TOTAL_DEBT", List.of("LongTermDebt", "LongTermDebtNoncurrent", "DebtInstrumentCarryingAmount"));
        CONCEPTS.put("CURRENT_ASSETS", List.of("AssetsCurrent"));
        CONCEPTS.put("CURRENT_LIABILITIES", List.of("LiabilitiesCurrent"));
        CONCEPTS.put("EPS_DILUTED", List.of("EarningsPerShareDiluted", "EarningsPerShareBasicAndDiluted"));
        CONCEPTS.put("SHARES_DILUTED", List.of("WeightedAverageNumberOfDilutedSharesOutstanding"));
        CONCEPTS.put("DIVIDENDS_PER_SHARE", List.of("CommonStockDividendsPerShareDeclared", "CommonStockDividendsPerShareCashPaid"));
    }

    private final Http http;
    private final Map<String, String> headers;
    private volatile Map<String, long[]> ciks; // ticker -> {cik, isFund}

    public SecSource(Http http, String userAgent) {
        this.http = http;
        this.headers = Map.of("User-Agent", userAgent, "Accept-Encoding", "identity");
    }

    public Optional<Profile> profile(String symbol) {
        long[] cik = cik(symbol);
        if (cik == null) return Optional.empty();
        JsonNode s = http.json(NAME, String.format(SUBMISSIONS, cik[0]), headers);
        if (s == null) return Optional.empty();
        String state = s.path("addresses").path("business").path("stateOrCountry").asText("");
        String domicile = US_STATES.contains(state) ? "USA" : null; // other EDGAR codes are not guessed
        String sicText = s.path("sicDescription").asText(null);
        return Optional.of(new Profile(symbol, s.path("name").asText(symbol), cik[1] == 1 ? "UNKNOWN" : sector(s.path("sic").asInt(0)),
                cik[1] == 1 ? "FUND" : "STOCK", sicText, domicile));
    }

    public Optional<List<Filing>> filings(String symbol) {
        long[] cik = cik(symbol);
        if (cik == null) return Optional.empty();
        JsonNode r = http.json(NAME, String.format(SUBMISSIONS, cik[0]), headers);
        if (r == null) return Optional.empty();
        JsonNode recent = r.path("filings").path("recent");
        List<Filing> out = new ArrayList<>();
        for (int i = 0; i < recent.path("form").size(); i++) {
            String acc = recent.path("accessionNumber").get(i).asText();
            String doc = recent.path("primaryDocument").path(i).asText("");
            String url = "https://www.sec.gov/Archives/edgar/data/" + cik[0] + "/" + acc.replace("-", "") + "/" + doc;
            String report = recent.path("reportDate").path(i).asText("");
            out.add(new Filing(recent.path("form").get(i).asText(), LocalDate.parse(recent.path("filingDate").get(i).asText()), acc, url,
                    report.isEmpty() ? null : LocalDate.parse(report)));
        }
        return Optional.of(out);
    }

    /** Annual statements use 10-K facts with a one-year duration; quarterly use 10-Q facts with a three-month duration. */
    public Optional<List<Statement>> statements(String symbol, String periodType) {
        long[] cik = cik(symbol);
        if (cik == null || cik[1] == 1) return Optional.empty();
        JsonNode facts = http.json(NAME, String.format(FACTS, cik[0]), headers);
        if (facts == null) return Optional.empty();
        JsonNode gaap = facts.path("facts").path("us-gaap");
        boolean annual = "ANNUAL".equals(periodType);
        Map<LocalDate, Map<String, Double>> byEnd = new TreeMap<>(Comparator.reverseOrder());
        Map<LocalDate, LocalDate> filed = new HashMap<>();
        for (var e : CONCEPTS.entrySet()) {
            for (String tag : e.getValue()) {
                JsonNode units = gaap.path(tag).path("units");
                if (units.isMissingNode()) continue;
                JsonNode list = units.elements().next();
                boolean found = false;
                for (JsonNode f : list) {
                    String form = f.path("form").asText();
                    if (annual ? !form.startsWith("10-K") : !form.startsWith("10-Q")) continue;
                    LocalDate end = LocalDate.parse(f.path("end").asText());
                    if (f.has("start")) {
                        long days = ChronoUnit.DAYS.between(LocalDate.parse(f.path("start").asText()), end);
                        if (annual ? days < 350 || days > 380 : days < 80 || days > 100) continue;
                    }
                    LocalDate fd = LocalDate.parse(f.path("filed").asText());
                    Map<String, Double> items = byEnd.computeIfAbsent(end, k -> new LinkedHashMap<>());
                    items.put(e.getKey(), f.path("val").asDouble()); // later filings overwrite: restatements win
                    filed.merge(end, fd, (a, b) -> a.isAfter(b) ? a : b);
                    found = true;
                }
                if (found) break;
            }
        }
        List<Statement> out = new ArrayList<>();
        byEnd.forEach((end, items) -> {
            if (items.containsKey("REVENUE") || items.containsKey("NET_INCOME")) out.add(new Statement(end, periodType, filed.get(end), items));
        });
        return Optional.of(out);
    }

    private long[] cik(String symbol) {
        if (ciks == null) {
            synchronized (this) {
                if (ciks == null) {
                    Map<String, long[]> m = new HashMap<>();
                    JsonNode t = http.json(NAME, TICKERS, headers);
                    if (t != null) t.forEach(n -> m.put(n.path("ticker").asText(), new long[]{n.path("cik_str").asLong(), 0}));
                    JsonNode f = http.json(NAME, FUND_TICKERS, headers);
                    if (f != null) f.path("data").forEach(r -> m.putIfAbsent(r.get(3).asText(), new long[]{r.get(0).asLong(), 1}));
                    ciks = m;
                }
            }
        }
        return ciks.get(symbol.replace('.', '-'));
    }

    /** SIC division to the spec's sector names. ponytail: coarse SIC ranges; refine with an SIC-4 table if it misleads. */
    static String sector(int sic) {
        if (sic == 0) return "UNKNOWN";
        if (sic >= 1300 && sic < 1400 || sic >= 2900 && sic < 3000) return "ENERGY";
        if (sic >= 1000 && sic < 1500 || sic >= 2600 && sic < 2700 || sic >= 2800 && sic < 2830 || sic >= 2840 && sic < 2900 || sic >= 3300 && sic < 3400) return "MATERIALS";
        if (sic >= 2830 && sic < 2840 || sic >= 3840 && sic < 3860 || sic >= 8000 && sic < 8100) return "HEALTH_CARE";
        if (sic >= 3570 && sic < 3580 || sic >= 3660 && sic < 3700 || sic >= 7370 && sic < 7380 || sic >= 3820 && sic < 3830) return "INFORMATION_TECHNOLOGY";
        if (sic >= 4800 && sic < 4900 || sic >= 7810 && sic < 7820 || sic == 2711) return "COMMUNICATION";
        if (sic >= 4900 && sic < 5000) return "UTILITIES";
        if (sic >= 6500 && sic < 6600 || sic == 6798) return "REAL_ESTATE";
        if (sic >= 6000 && sic < 6800) return "FINANCIALS";
        if (sic >= 2000 && sic < 2200 || sic >= 5400 && sic < 5500 || sic >= 2840 && sic < 2850) return "CONSUMER_STAPLES";
        if (sic >= 5000 && sic < 6000 || sic >= 7000 && sic < 8000 || sic >= 2300 && sic < 2400 || sic >= 3710 && sic < 3720) return "CONSUMER_DISCRETIONARY";
        return "INDUSTRIALS";
    }

    private static final Set<String> US_STATES = Set.of("AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "FL", "GA", "HI", "ID", "IL", "IN", "IA",
            "KS", "KY", "LA", "ME", "MD", "MA", "MI", "MN", "MS", "MO", "MT", "NE", "NV", "NH", "NJ", "NM", "NY", "NC", "ND", "OH", "OK", "OR",
            "PA", "RI", "SC", "SD", "TN", "TX", "UT", "VT", "VA", "WA", "WV", "WI", "WY", "DC", "PR");
}
