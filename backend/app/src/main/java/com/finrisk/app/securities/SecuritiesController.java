package com.finrisk.app.securities;

import com.fasterxml.jackson.databind.JsonNode;
import com.finrisk.api.model.SecuritySearchResponse;
import com.finrisk.api.model.SecuritySearchResult;
import com.finrisk.api.model.SecurityType;
import com.finrisk.api.web.SecuritiesApi;
import com.finrisk.marketdata.SymbolPolicy;
import com.finrisk.marketdata.source.JdkHttpFetcher;
import com.finrisk.marketdata.sources.Http;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * The security master: every US-listed stock and ETF from the Nasdaq Trader symbol directory (SEC tickers as fallback),
 * kept in a `securities` table and searched in memory, so typing costs no database reads.
 */
@RestController
public class SecuritiesController implements SecuritiesApi {
    private static final Logger log = LoggerFactory.getLogger(SecuritiesController.class);
    private static final Duration REFRESH_EVERY = Duration.ofDays(7);
    private static final Map<String, String> EXCHANGES = Map.of("A", "NYSE AMERICAN", "N", "NYSE", "P", "NYSE ARCA", "Z", "CBOE BZX", "V", "IEX");

    public record Security(String symbol, String name, String type, String exchange) {}

    private final JdbcClient db;
    private final TransactionTemplate tx;
    private final Http http = new Http(new JdkHttpFetcher());
    private final String secAgent;
    private final Map<String, Boolean> seeded = SeedUniverse.load();
    private volatile List<Security> all = List.of();

    private final com.finrisk.app.lens.Logos logos;

    public SecuritiesController(JdbcClient db, TransactionTemplate tx, com.finrisk.app.lens.Logos logos, @Value("${SEC_USER_AGENT:FinRisk personal project admin@example.com}") String secAgent) {
        this.db = db;
        this.logos = logos;
        this.tx = tx;
        this.secAgent = secAgent;
    }

    @Override
    public ResponseEntity<SecuritySearchResponse> searchSecurities(String q, Integer limit) {
        if (all.isEmpty()) loadFromDb();
        String query = q.trim(), upper = query.toUpperCase(Locale.ROOT), lower = query.toLowerCase(Locale.ROOT);
        record Hit(Security s, int rank) {}
        List<SecuritySearchResult> results = all.stream().map(s -> new Hit(s, rank(s, upper, lower))).filter(h -> h.rank() < 5)
                .sorted(Comparator.comparingInt(Hit::rank).thenComparing(h -> !seeded.containsKey(h.s().symbol()))
                        .thenComparingInt(h -> h.s().symbol().length()).thenComparing(h -> h.s().symbol()))
                .limit(limit).map(h -> new SecuritySearchResult().symbol(h.s().symbol()).name(h.s().name()).type(SecurityType.fromValue(h.s().type()))
                        .exchange(h.s().exchange()).seeded(seeded.containsKey(h.s().symbol()))).toList();
        var logoUrls = logos.stored(results.stream().map(SecuritySearchResult::getSymbol).toList());
        results.forEach(r -> r.setLogoUrl(logoUrls.get(r.getSymbol())));
        return ResponseEntity.ok(new SecuritySearchResponse().query(query).results(results));
    }

    /** 0 exact ticker, 1 ticker prefix, 2 a name word starting with the query, 3 contains, 4 typo match, 5 no match. */
    static int rank(Security s, String upper, String lower) {
        if (s.symbol().equals(upper)) return 0;
        if (s.symbol().startsWith(upper)) return 1;
        String name = s.name().toLowerCase(Locale.ROOT);
        if (name.startsWith(lower) || name.contains(" " + lower)) return 2;
        if (name.contains(lower) || s.symbol().contains(upper)) return 3;
        if (lower.length() >= 4) { // typos: one edit, two for long queries; a swap of two letters counts as one
            int allowed = lower.length() >= 7 ? 2 : 1;
            for (String word : name.split("[^a-z0-9]+"))
                for (int len = lower.length() - allowed; len <= lower.length() + allowed; len++)
                    if (len >= 3 && len <= word.length() && distance(word.substring(0, len), lower) <= allowed) return 4;
        }
        return 5;
    }

    /** Edit distance where swapping two neighbouring letters counts as one edit (optimal string alignment). */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++)
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        return d[a.length()][b.length()];
    }

    private synchronized void loadFromDb() {
        if (!all.isEmpty()) return;
        List<Security> rows = db.sql("SELECT symbol, name, type, exchange FROM securities").query(Security.class).list();
        if (rows.isEmpty()) {
            // first boot before the wake-up refresh finished: search the seed universe meanwhile
            rows = seeded.entrySet().stream().map(e -> new Security(e.getKey(), e.getKey(), e.getValue() ? "FUND" : "STOCK", null)).toList();
        }
        all = rows;
    }

    /** Called by the wake-up check: reloads the directory when the stored copy is older than a week. */
    public void refreshIfDue() {
        OffsetDateTime last = db.sql("SELECT fetched_at FROM market_cache WHERE resource = 'securities' AND cache_key = 'all'")
                .query(OffsetDateTime.class).optional().orElse(null);
        if (last != null && last.toInstant().isAfter(Instant.now().minus(REFRESH_EVERY))) {
            all = List.of();
            loadFromDb();
            return;
        }
        List<Security> fresh = fetchNasdaq();
        String source = "nasdaqtrader";
        if (fresh.isEmpty()) { fresh = fetchSec(); source = "sec"; }
        if (fresh.isEmpty()) { log.warn("No security directory source answered; keeping the stored list"); return; }
        List<Security> rows = fresh;
        String src = source;
        tx.executeWithoutResult(st -> {
            db.sql("DELETE FROM securities").update();
            for (int i = 0; i < rows.size(); i += 1000) { // multi-row INSERTs: about 12 statements, not 12k (Prisma counts operations)
                List<Security> chunk = rows.subList(i, Math.min(rows.size(), i + 1000));
                List<Object> args = new ArrayList<>();
                chunk.forEach(x -> { args.add(x.symbol()); args.add(x.name()); args.add(x.type()); args.add(x.exchange()); });
                db.sql("INSERT INTO securities(symbol, name, type, exchange) VALUES " + String.join(",", Collections.nCopies(chunk.size(), "(?,?,?,?)")))
                        .params(args).update();
            }
            OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            if (db.sql("UPDATE market_cache SET payload = ?, source = ?, fetched_at = ? WHERE resource = 'securities' AND cache_key = 'all'").params(String.valueOf(rows.size()), src, now).update() == 0)
                db.sql("INSERT INTO market_cache(resource, cache_key, payload, source, fetched_at) VALUES ('securities','all',?,?,?)").params(String.valueOf(rows.size()), src, now).update();
        });
        all = rows;
        log.info("Security master refreshed from {}: {} symbols", source, rows.size());
    }

    private List<Security> fetchNasdaq() {
        Map<String, Security> out = new LinkedHashMap<>();
        try {
            parse(http.text("nasdaqtrader", "https://www.nasdaqtrader.com/dynamic/SymDir/nasdaqlisted.txt", Map.of()), 0, 1, -1, 6, 3, "NASDAQ", out);
            parse(http.text("nasdaqtrader", "https://www.nasdaqtrader.com/dynamic/SymDir/otherlisted.txt", Map.of()), 0, 1, 2, 4, 6, null, out);
        } catch (RuntimeException e) {
            log.warn("Nasdaq Trader directory unavailable: {}", e.getMessage());
            return List.of();
        }
        return new ArrayList<>(out.values());
    }

    /** Pipe-delimited directory file; the last line is a file-creation footer. */
    private static void parse(String text, int sym, int name, int exch, int etf, int test, String fixedExchange, Map<String, Security> out) {
        if (text == null) return;
        String[] lines = text.split("\r?\n");
        for (int i = 1; i < lines.length; i++) {
            String[] c = lines[i].split("\\|", -1);
            if (c.length <= Math.max(etf, test) || "Y".equals(c[test])) continue;
            String symbol = c[sym].trim();
            if (!SymbolPolicy.isValid(symbol) || symbol.contains("$")) continue;
            String exchange = fixedExchange != null ? fixedExchange : EXCHANGES.getOrDefault(c[exch], c[exch]);
            out.putIfAbsent(symbol, new Security(symbol, c[name].trim(), "Y".equals(c[etf]) ? "FUND" : "STOCK", exchange));
        }
    }

    private List<Security> fetchSec() {
        try {
            JsonNode n = http.json("sec", "https://www.sec.gov/files/company_tickers_exchange.json", Map.of("User-Agent", secAgent));
            if (n == null) return List.of();
            List<Security> out = new ArrayList<>();
            for (JsonNode r : n.path("data")) { // [cik, name, ticker, exchange]
                String symbol = r.get(2).asText();
                if (SymbolPolicy.isValid(symbol)) out.add(new Security(symbol, r.get(1).asText(), "STOCK", r.path(3).asText(null)));
            }
            return out;
        } catch (RuntimeException e) {
            log.warn("SEC ticker list unavailable: {}", e.getMessage());
            return List.of();
        }
    }
}
