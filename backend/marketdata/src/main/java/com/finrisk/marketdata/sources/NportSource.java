package com.finrisk.marketdata.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.finrisk.marketdata.ReferenceData.FundHoldings;
import com.finrisk.marketdata.ReferenceData.Holding;
import com.finrisk.marketdata.source.HttpFetcher;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Full ETF holdings from the fund's latest public SEC N-PORT report (quarterly, about 60 days late, public domain).
 * The fund's series id comes from SEC's fund ticker file; EDGAR's browse feed finds that series' latest report.
 * Holdings carry CUSIPs, mapped to tickers through OpenFIGI (biggest weights first, so a spent budget costs little coverage).
 * Unit investment trusts (SPY, DIA) do not file N-PORT: they fall through to the next layer.
 */
public final class NportSource {
    public static final String NAME = "sec-nport";
    private static final Pattern ACCESSION = Pattern.compile("<accession-number>([0-9-]+)</accession-number>");
    private static final Pattern CIK = Pattern.compile("/Archives/edgar/data/(\\d+)/");

    private final Http http;
    private final Map<String, String> headers;
    private final String figiKey;
    private final ObjectMapper json = new ObjectMapper();
    private volatile Map<String, long[]> series;            // fund ticker -> {cik} ; series id kept apart
    private volatile Map<String, String> seriesIds;
    /** CUSIP -> ticker ("" = OpenFIGI had no US ticker). In memory; the resulting holdings are stored for 30 days anyway. */
    public final Map<String, String> cusipTickers = new java.util.concurrent.ConcurrentHashMap<>();

    public NportSource(Http http, String secUserAgent, String figiKey) {
        this.http = http;
        this.headers = Map.of("User-Agent", secUserAgent, "Accept-Encoding", "identity");
        this.figiKey = figiKey == null ? "" : figiKey;
    }

    public Optional<FundHoldings> holdings(String fund) {
        loadSeries();
        String sid = seriesIds.get(fund);
        if (sid == null) return Optional.empty();
        String atom = http.text("sec", "https://www.sec.gov/cgi-bin/browse-edgar?action=getcompany&CIK=" + sid
                + "&type=NPORT-P&dateb=&owner=include&count=10&output=atom", headers);
        if (atom == null) return Optional.empty();
        Matcher acc = ACCESSION.matcher(atom), cik = CIK.matcher(atom);
        if (!acc.find() || !cik.find()) return Optional.empty();
        String xml = http.text("sec", "https://www.sec.gov/Archives/edgar/data/" + cik.group(1) + "/" + acc.group(1).replace("-", "") + "/primary_doc.xml", headers);
        if (xml == null) return Optional.empty();
        record Row(String cusip, String name, double weight) {}
        List<Row> rows = new ArrayList<>();
        LocalDate asOf;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document d = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            asOf = LocalDate.parse(text(d.getDocumentElement(), "repPdDate"));
            NodeList list = d.getElementsByTagName("invstOrSec");
            for (int i = 0; i < list.getLength(); i++) {
                Element e = (Element) list.item(i);
                String cat = text(e, "assetCat"), cusip = text(e, "cusip"), pct = text(e, "pctVal");
                if (cusip == null || pct == null || !"EC".equals(cat) && !"EP".equals(cat) || "000000000".equals(cusip)) continue; // equities only
                rows.add(new Row(cusip, text(e, "name"), Double.parseDouble(pct) / 100));
            }
        } catch (Exception e) {
            return Optional.empty();
        }
        rows.sort(Comparator.comparingDouble(Row::weight).reversed()); // map the biggest weights first: a spent budget then costs little coverage
        map(rows.stream().map(Row::cusip).filter(c -> !cusipTickers.containsKey(c)).distinct().toList());
        List<Holding> holdings = new ArrayList<>();
        for (Row r : rows) {
            String t = cusipTickers.get(r.cusip());
            if (t != null && !t.isEmpty()) holdings.add(new Holding(t, r.name(), r.weight()));
        }
        holdings.sort(Comparator.comparingDouble(Holding::weight).reversed());
        return holdings.isEmpty() ? Optional.empty()
                : Optional.of(new FundHoldings(fund, asOf, holdings.stream().mapToDouble(Holding::weight).sum(), holdings));
    }

    /** OpenFIGI: 10 CUSIPs per request without a key (25 requests a minute), 100 with a free key. */
    private void map(List<String> cusips) {
        int batch = figiKey.isBlank() ? 10 : 100;
        for (int i = 0; i < cusips.size(); i += batch) {
            List<String> chunk = cusips.subList(i, Math.min(cusips.size(), i + batch));
            ArrayNode jobs = json.createArrayNode();
            chunk.forEach(c -> jobs.addObject().put("idType", "ID_CUSIP").put("idValue", c).put("exchCode", "US"));
            JsonNode res;
            try {
                res = http.post("openfigi", "https://api.openfigi.com/v3/mapping", jobs.toString(),
                        figiKey.isBlank() ? Map.of("Content-Type", "application/json") : Map.of("Content-Type", "application/json", "X-OPENFIGI-APIKEY", figiKey));
            } catch (com.finrisk.marketdata.source.SourceUnavailableException e) {
                return; // budget or outage: unmapped holdings drop out and coverage shows it; the next refresh maps the rest
            }
            if (res == null || !res.isArray()) return;
            for (int k = 0; k < chunk.size() && k < res.size(); k++) {
                JsonNode data = res.get(k).path("data");
                cusipTickers.put(chunk.get(k), data.isArray() && !data.isEmpty() ? data.get(0).path("ticker").asText("").replace('/', '.') : "");
            }
        }
    }

    private void loadSeries() {
        if (seriesIds != null) return;
        synchronized (this) {
            if (seriesIds != null) return;
            Map<String, String> m = new HashMap<>();
            JsonNode n = http.json("sec", "https://www.sec.gov/files/company_tickers_mf.json", headers);
            if (n != null) n.path("data").forEach(r -> m.putIfAbsent(r.get(3).asText(), r.get(1).asText())); // [cik, seriesId, classId, symbol]
            seriesIds = m;
        }
    }

    private static String text(Element e, String tag) {
        NodeList n = e.getElementsByTagName(tag);
        return n.getLength() == 0 || n.item(0).getTextContent().isBlank() ? null : n.item(0).getTextContent().trim();
    }
}
