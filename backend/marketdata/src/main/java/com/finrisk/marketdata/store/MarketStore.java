package com.finrisk.marketdata.store;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

/** Shared market data, one row per (resource, key) in canonical JSON. Every row keeps its source and fetch time. */
public class MarketStore {
    private final JdbcClient db;
    /** Hot rows in memory for 5 minutes: repeated reads cost no database operation (Prisma bills per operation). */
    private final com.github.benmanes.caffeine.cache.Cache<String, Optional<Row>> hot =
            com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(5_000).expireAfterWrite(java.time.Duration.ofMinutes(5)).build();

    public MarketStore(JdbcClient db) { this.db = db; }

    public record Row(String payload, String source, Instant fetchedAt) {}

    public Optional<Row> get(String resource, String key) {
        return hot.get(resource + "|" + key, k -> load(resource, key));
    }

    private Optional<Row> load(String resource, String key) {
        return db.sql("SELECT payload, source, fetched_at FROM market_cache WHERE resource = ? AND cache_key = ?")
                .params(resource, key)
                .query((rs, i) -> new Row(rs.getString(1), rs.getString(2), rs.getObject(3, OffsetDateTime.class).toInstant()))
                .optional();
    }

    public void put(String resource, String key, String payload, String source, Instant fetchedAt) {
        OffsetDateTime at = fetchedAt.atOffset(ZoneOffset.UTC);
        int updated = db.sql("UPDATE market_cache SET payload = ?, source = ?, fetched_at = ? WHERE resource = ? AND cache_key = ?")
                .params(payload, source, at, resource, key).update();
        if (updated == 0) {
            db.sql("INSERT INTO market_cache(resource, cache_key, payload, source, fetched_at) VALUES (?,?,?,?,?)")
                    .params(resource, key, payload, source, at).update();
        }
        hot.put(resource + "|" + key, Optional.of(new Row(payload, source, fetchedAt)));
    }

    /** Resource name, row count and newest fetch, for the admin data-status page. */
    public record Summary(String resource, long rows, Instant newest) {}

    public java.util.List<Summary> summary() {
        return db.sql("SELECT resource, COUNT(*), MAX(fetched_at) FROM market_cache GROUP BY resource ORDER BY resource")
                .query((rs, i) -> new Summary(rs.getString(1), rs.getLong(2), rs.getObject(3, OffsetDateTime.class).toInstant())).list();
    }
}
