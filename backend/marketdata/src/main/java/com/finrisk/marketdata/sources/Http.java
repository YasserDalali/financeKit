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

    /**
     * Published free-tier limits per source: {per minute, per hour, per day, per month}; 0 = none published.
     * ponytail: counters live in memory and reset on restart; persist them if restarts start to overspend a quota.
     */
    public static final Map<String, int[]> LIMITS = Map.of(
            "sec", new int[]{500, 0, 0, 0}, "tiingo", new int[]{0, 50, 1000, 0}, "finnhub", new int[]{55, 0, 0, 0},
            "bls", new int[]{0, 0, 450, 0}, "fred", new int[]{110, 0, 0, 0}, "comtrade", new int[]{0, 0, 450, 0},
            "yahoo", new int[]{60, 0, 0, 0}, "nasdaqtrader", new int[]{10, 0, 0, 0}, "openfigi", new int[]{24, 0, 0, 0});

    /** Calls per source: {this minute, this hour, today, this month}, plus the window each counter belongs to. */
    public static final Map<String, int[]> USAGE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, long[]> WINDOWS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Counts the call, or throws SourceUnavailableException when a budget is spent so the waterfall skips this layer. */
    static void spend(String source) {
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC);
        long[] current = {now.toEpochSecond() / 60, now.toEpochSecond() / 3600, now.toLocalDate().toEpochDay(), now.getYear() * 12L + now.getMonthValue()};
        int[] used = USAGE.computeIfAbsent(source, k -> new int[4]);
        long[] window = WINDOWS.computeIfAbsent(source, k -> current.clone());
        int[] limit = LIMITS.getOrDefault(source, new int[4]);
        synchronized (used) {
            for (int i = 0; i < 4; i++) if (window[i] != current[i]) { window[i] = current[i]; used[i] = 0; }
            for (int i = 0; i < 4; i++)
                if (limit[i] > 0 && used[i] >= limit[i]) throw new SourceUnavailableException(source + " budget spent for this " + new String[]{"minute", "hour", "day", "month"}[i]);
            for (int i = 0; i < 4; i++) used[i]++;
        }
    }

    public String text(String source, String url, Map<String, String> headers) {
        spend(source);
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

    /** POST a JSON body; same status rules as GET. */
    public JsonNode post(String source, String url, String body, Map<String, String> headers) {
        spend(source);
        try {
            var b = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(30))
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body));
            headers.forEach(b::header);
            var r = CLIENT.send(b.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 404) return null;
            if (r.statusCode() != 200) throw new SourceUnavailableException(source + " returned HTTP " + r.statusCode());
            return json.readTree(r.body());
        } catch (IOException e) {
            throw new SourceUnavailableException(source + " unreachable: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceUnavailableException(source + " interrupted");
        }
    }

    private static final java.net.http.HttpClient CLIENT = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(10)).build();

    public static String enc(String v) { return URLEncoder.encode(v, StandardCharsets.UTF_8); }

    /** Number from a node that may be numeric, a numeric string, or {raw: n}. Null when absent or not a number. */
    public static Double num(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) return null;
        if (n.has("raw")) n = n.get("raw");
        if (n.isNumber()) return n.asDouble();
        try { return Double.parseDouble(n.asText().replace(",", "")); } catch (NumberFormatException e) { return null; }
    }
}
