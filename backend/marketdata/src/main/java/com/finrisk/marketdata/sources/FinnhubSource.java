package com.finrisk.marketdata.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.finrisk.marketdata.Peer;
import com.finrisk.marketdata.SignalsData.Earnings;
import com.finrisk.marketdata.SignalsData.InsiderTrade;
import com.finrisk.marketdata.SignalsData.Trend;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Finnhub free tier (personal use): peers, insider transactions, recommendation trends, earnings calendar. */
public final class FinnhubSource {
    public static final String NAME = "finnhub";
    private static final String BASE = "https://finnhub.io/api/v1";
    private final Http http;
    private final String key;

    public FinnhubSource(Http http, String key) { this.http = http; this.key = key == null ? "" : key; }

    public boolean available() { return !key.isBlank(); }

    private JsonNode get(String path) { return http.json(NAME, BASE + path + (path.contains("?") ? "&" : "?") + "token=" + Http.enc(key)); }

    /** profile2 logo; an empty string when Finnhub knows the symbol but has no logo (funds), so that answer is stored too. */
    public Optional<String> logo(String symbol) {
        JsonNode n = get("/stock/profile2?symbol=" + Http.enc(symbol));
        if (n == null || !n.isObject()) return Optional.empty();
        return Optional.of(n.path("logo").asText(""));
    }

    public Optional<List<Peer>> peers(String symbol, int limit) {
        JsonNode n = get("/stock/peers?symbol=" + Http.enc(symbol));
        if (n == null || !n.isArray()) return Optional.empty();
        List<Peer> out = new ArrayList<>();
        for (JsonNode p : n) if (!p.asText().equalsIgnoreCase(symbol) && out.size() < limit) out.add(new Peer(p.asText(), null));
        return Optional.of(out);
    }

    public Optional<List<InsiderTrade>> insiders(String symbol) {
        JsonNode n = get("/stock/insider-transactions?symbol=" + Http.enc(symbol));
        if (n == null) return Optional.empty();
        List<InsiderTrade> out = new ArrayList<>();
        for (JsonNode t : n.path("data")) {
            double change = t.path("change").asDouble();
            if (change == 0 || t.path("transactionDate").asText().isEmpty()) continue;
            out.add(new InsiderTrade(t.path("name").asText(), LocalDate.parse(t.path("transactionDate").asText()), t.path("transactionCode").asText(),
                    Math.abs(change), change > 0, Http.num(t.get("transactionPrice")), Http.num(t.get("share")), null));
        }
        return Optional.of(out);
    }

    public Optional<List<Trend>> recommendations(String symbol) {
        JsonNode n = get("/stock/recommendation?symbol=" + Http.enc(symbol));
        if (n == null || !n.isArray()) return Optional.empty();
        List<Trend> out = new ArrayList<>();
        for (JsonNode t : n) out.add(new Trend(t.path("period").asText().substring(0, 7), t.path("strongBuy").asInt(), t.path("buy").asInt(),
                t.path("hold").asInt(), t.path("sell").asInt(), t.path("strongSell").asInt()));
        return Optional.of(out);
    }

    public Optional<Earnings> nextEarnings(String symbol, LocalDate today) {
        JsonNode n = get("/calendar/earnings?symbol=" + Http.enc(symbol) + "&from=" + today + "&to=" + today.plusDays(120));
        if (n == null) return Optional.empty();
        Earnings best = null;
        for (JsonNode e : n.path("earningsCalendar")) {
            LocalDate d = LocalDate.parse(e.path("date").asText());
            String hour = e.path("hour").asText("");
            if (best == null || d.isBefore(best.date())) best = new Earnings(d, hour.equals("bmo") || hour.equals("amc") ? hour : null);
        }
        return Optional.ofNullable(best);
    }
}
