package com.finrisk.marketdata.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.marketdata.source.HttpFetcher;
import com.finrisk.marketdata.source.SourceUnavailableException;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** GET with the house rules: 200 = data, 404 = no data (null), anything else = source unavailable. URLs never reach messages. */
public final class Http {
    private final HttpFetcher fetcher;
    private final ObjectMapper json = new ObjectMapper();

    public Http(HttpFetcher fetcher) { this.fetcher = fetcher; }

    /** Calls per source today and this month, for the admin budget view. ponytail: in memory, resets on restart. */
    public static final Map<String, int[]> USAGE = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile java.time.LocalDate usageDay = java.time.LocalDate.now();

    private static void count(String source) {
        java.time.LocalDate today = java.time.LocalDate.now();
        if (!today.equals(usageDay)) {
            boolean newMonth = today.getMonthValue() != usageDay.getMonthValue();
            USAGE.values().forEach(u -> { u[0] = 0; if (newMonth) u[1] = 0; });
            usageDay = today;
        }
        int[] u = USAGE.computeIfAbsent(source, k -> new int[2]);
        synchronized (u) { u[0]++; u[1]++; }
    }

    public String text(String source, String url, Map<String, String> headers) {
        count(source);
        try {
            HttpFetcher.HttpResult r = fetcher.get(url, headers);
            if (r.status() == 404) return null;
            if (r.status() != 200) throw new SourceUnavailableException(source + " returned HTTP " + r.status());
            return r.body();
        } catch (IOException e) {
            throw new SourceUnavailableException(source + " unreachable: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceUnavailableException(source + " interrupted");
        }
    }

    public JsonNode json(String source, String url, Map<String, String> headers) {
        String body = text(source, url, headers);
        if (body == null || body.isBlank()) return null;
        try {
            return json.readTree(body);
        } catch (IOException e) {
            throw new SourceUnavailableException(source + " returned invalid JSON");
        }
    }

    public JsonNode json(String source, String url) { return json(source, url, Map.of()); }

    public static String enc(String v) { return URLEncoder.encode(v, StandardCharsets.UTF_8); }

    /** Number from a node that may be numeric, a numeric string, or {raw: n}. Null when absent or not a number. */
    public static Double num(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) return null;
        if (n.has("raw")) n = n.get("raw");
        if (n.isNumber()) return n.asDouble();
        try { return Double.parseDouble(n.asText().replace(",", "")); } catch (NumberFormatException e) { return null; }
    }
}
