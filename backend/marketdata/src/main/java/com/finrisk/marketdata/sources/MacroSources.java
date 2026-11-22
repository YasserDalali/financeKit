package com.finrisk.marketdata.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.finrisk.marketdata.MacroData.FactorReturn;
import com.finrisk.marketdata.MacroData.Point;
import com.finrisk.marketdata.MacroData.Range;
import com.finrisk.marketdata.MacroData.TradeFlow;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.zip.ZipInputStream;

/**
 * The macro adapters, each a few lines: BLS, NY Fed, EIA, FRED (live only), World Bank, Kenneth French,
 * UN Comtrade and the NBER recession table (a static resource file).
 */
public final class MacroSources {
    public static final String BLS = "bls", NYFED = "nyfed", EIA = "eia", FRED = "fred", WORLD_BANK = "worldbank",
            FRENCH = "french", COMTRADE = "comtrade", NBER = "nber";

    public static final Map<String, String> BLS_IDS = Map.of("CPI", "CUUR0000SA0", "UNEMPLOYMENT", "LNS14000000");
    public static final Map<String, String> EIA_IDS = Map.of("WTI", "RWTC", "BRENT", "RBRTE");
    public static final Map<String, String> FRED_IDS = Map.of("CPI", "CPIAUCSL", "UNEMPLOYMENT", "UNRATE", "REAL_GDP", "GDPC1",
            "FED_FUNDS", "FEDFUNDS", "T10Y", "DGS10", "WTI", "DCOILWTICO", "BRENT", "DCOILBRENTEU", "NATGAS", "DHHNGSP", "COPPER", "PCOPPUSDM");
    public static final Map<String, String> WB_IDS = Map.of("GDP_GROWTH", "NY.GDP.MKTP.KD.ZG", "INFLATION", "FP.CPI.TOTL.ZG", "UNEMPLOYMENT", "SL.UEM.TOTL.ZS");
    /** ISO3 to UN M49 for the reporters most stress scenarios need. ponytail: extend the table when a country is missing. */
    public static final Map<String, String> M49 = Map.ofEntries(Map.entry("USA", "842"), Map.entry("CHN", "156"), Map.entry("DEU", "276"),
            Map.entry("JPN", "392"), Map.entry("MEX", "484"), Map.entry("CAN", "124"), Map.entry("GBR", "826"), Map.entry("FRA", "251"),
            Map.entry("IND", "699"), Map.entry("KOR", "410"), Map.entry("TWN", "490"), Map.entry("VNM", "704"), Map.entry("WLD", "0"));

    private final Http http;
    private final String blsKey, eiaKey, fredKey, comtradeKey;

    public MacroSources(Http http, String blsKey, String eiaKey, String fredKey, String comtradeKey) {
        this.http = http;
        this.blsKey = nz(blsKey);
        this.eiaKey = nz(eiaKey);
        this.fredKey = nz(fredKey);
        this.comtradeKey = nz(comtradeKey);
    }

    public boolean eia() { return !eiaKey.isBlank(); }
    public boolean fred() { return !fredKey.isBlank(); }
    public boolean comtrade() { return !comtradeKey.isBlank(); }

    /** Monthly BLS series, last 20 years (10 without a key). */
    public Optional<List<Point>> bls(String id) {
        int to = LocalDate.now().getYear(), from = to - (blsKey.isBlank() ? 9 : 19);
        JsonNode n = http.json(BLS, "https://api.bls.gov/publicAPI/v2/timeseries/data/" + id + "?startyear=" + from + "&endyear=" + to
                + (blsKey.isBlank() ? "" : "&registrationkey=" + Http.enc(blsKey)));
        if (n == null || !"REQUEST_SUCCEEDED".equals(n.path("status").asText())) return Optional.empty();
        List<Point> out = new ArrayList<>();
        for (JsonNode d : n.path("Results").path("series").path(0).path("data")) {
            String p = d.path("period").asText();
            if (!p.startsWith("M") || p.equals("M13")) continue;
            Double v = Http.num(d.get("value"));
            if (v != null) out.add(new Point(YearMonth.of(d.path("year").asInt(), Integer.parseInt(p.substring(1))).atDay(1), v));
        }
        out.sort(Comparator.comparing(Point::date));
        return Optional.of(out);
    }

    /** Effective federal funds rate (percent), daily, last 5 years. */
    public Optional<List<Point>> fedFunds() {
        LocalDate to = LocalDate.now();
        JsonNode n = http.json(NYFED, "https://markets.newyorkfed.org/api/rates/unsecured/effr/search.json?startDate=" + to.minusYears(5) + "&endDate=" + to);
        if (n == null) return Optional.empty();
        List<Point> out = new ArrayList<>();
        for (JsonNode r : n.path("refRates")) out.add(new Point(LocalDate.parse(r.path("effectiveDate").asText()), r.path("percentRate").asDouble()));
        out.sort(Comparator.comparing(Point::date));
        return Optional.of(out);
    }

    public Optional<List<Point>> eia(String series) {
        JsonNode n = http.json(EIA, "https://api.eia.gov/v2/petroleum/pri/spt/data/?api_key=" + Http.enc(eiaKey)
                + "&frequency=daily&data[0]=value&facets[series][]=" + series + "&sort[0][column]=period&sort[0][direction]=desc&length=5000");
        if (n == null) return Optional.empty();
        List<Point> out = new ArrayList<>();
        for (JsonNode d : n.path("response").path("data")) {
            Double v = Http.num(d.get("value"));
            if (v != null) out.add(new Point(LocalDate.parse(d.path("period").asText()), v));
        }
        out.sort(Comparator.comparing(Point::date));
        return Optional.of(out);
    }

    /** FRED terms forbid storing: callers must use a live-only policy. */
    public Optional<List<Point>> fred(String id) {
        JsonNode n = http.json(FRED, "https://api.stlouisfed.org/fred/series/observations?series_id=" + id + "&api_key=" + Http.enc(fredKey) + "&file_type=json");
        if (n == null) return Optional.empty();
        List<Point> out = new ArrayList<>();
        for (JsonNode o : n.path("observations")) {
            Double v = Http.num(o.get("value"));
            if (v != null) out.add(new Point(LocalDate.parse(o.path("date").asText()), v));
        }
        return Optional.of(out);
    }

    public Optional<List<Point>> worldBank(String iso3, String indicator) {
        JsonNode n = http.json(WORLD_BANK, "https://api.worldbank.org/v2/country/" + Http.enc(iso3) + "/indicator/" + indicator + "?format=json&per_page=100");
        if (n == null || !n.isArray() || n.size() < 2) return Optional.empty();
        List<Point> out = new ArrayList<>();
        for (JsonNode d : n.get(1)) {
            Double v = Http.num(d.get("value"));
            if (v != null) out.add(new Point(LocalDate.of(d.path("date").asInt(), 12, 31), v));
        }
        out.sort(Comparator.comparing(Point::date));
        return Optional.of(out);
    }

    /** Fama-French three factors, monthly, from the zipped CSV (percent to decimal). */
    public Optional<List<FactorReturn>> french() {
        try {
            HttpResponse<InputStream> r = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()
                    .send(HttpRequest.newBuilder(URI.create("https://mba.tuck.dartmouth.edu/pages/faculty/ken.french/ftp/F-F_Research_Data_Factors_CSV.zip"))
                            .timeout(Duration.ofSeconds(30)).build(), HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) throw new com.finrisk.marketdata.source.SourceUnavailableException(FRENCH + " returned HTTP " + r.statusCode());
            try (ZipInputStream zip = new ZipInputStream(r.body())) {
                if (zip.getNextEntry() == null) return Optional.empty();
                BufferedReader in = new BufferedReader(new InputStreamReader(zip, StandardCharsets.UTF_8));
                List<FactorReturn> out = new ArrayList<>();
                String[] names = {"MKT_RF", "SMB", "HML", "RF"};
                for (String line; (line = in.readLine()) != null; ) {
                    String[] c = line.trim().split("\\s*,\\s*");
                    if (c.length == 5 && c[0].matches("\\d{6}")) {
                        LocalDate month = YearMonth.of(Integer.parseInt(c[0].substring(0, 4)), Integer.parseInt(c[0].substring(4))).atDay(1);
                        for (int i = 0; i < 4; i++) out.add(new FactorReturn(month, names[i], Double.parseDouble(c[i + 1]) / 100));
                    } else if (!out.isEmpty() && c[0].isEmpty()) {
                        break; // the annual section follows the monthly one
                    }
                }
                return Optional.of(out);
            }
        } catch (java.io.IOException e) {
            throw new com.finrisk.marketdata.source.SourceUnavailableException(FRENCH + " unreachable");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new com.finrisk.marketdata.source.SourceUnavailableException(FRENCH + " interrupted");
        }
    }

    public Optional<List<TradeFlow>> comtrade(String reporter, String partner, int year, String hs) {
        String r = M49.get(reporter), p = M49.get(partner);
        if (r == null || p == null) return Optional.empty();
        JsonNode n = http.json(COMTRADE, "https://comtradeapi.un.org/data/v1/get/C/A/HS?reporterCode=" + r + "&partnerCode=" + p + "&period=" + year
                + "&cmdCode=" + (hs == null || hs.isBlank() ? "TOTAL" : Http.enc(hs)) + "&flowCode=M,X", Map.of("Ocp-Apim-Subscription-Key", comtradeKey));
        if (n == null) return Optional.empty();
        List<TradeFlow> out = new ArrayList<>();
        for (JsonNode d : n.path("data")) {
            Double v = Http.num(d.get("primaryValue"));
            if (v == null) continue;
            String cmd = d.path("cmdCode").asText();
            out.add(new TradeFlow(d.path("refYear").asInt(year), reporter, partner, "M".equals(d.path("flowCode").asText()) ? "IMPORT" : "EXPORT", v,
                    "TOTAL".equals(cmd) ? null : cmd));
        }
        return Optional.of(out);
    }

    /** NBER business-cycle peaks and troughs since 1948, from the bundled resource file. */
    public static List<Range> nber() {
        try (InputStream in = MacroSources.class.getResourceAsStream("/nber-recessions.csv")) {
            List<Range> out = new ArrayList<>();
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] c = line.trim().split(",");
                if (c.length == 2 && c[0].matches("\\d{4}-\\d{2}")) out.add(new Range(YearMonth.parse(c[0]).atDay(1), YearMonth.parse(c[1]).atEndOfMonth()));
            }
            return out;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
