package com.finrisk.app.lens;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Logo URLs for lists: one read of what the store already holds. Never calls a source, so a list stays fast. */
@Component
public class Logos {
    private final JdbcClient db;
    private final ObjectMapper json = new ObjectMapper();

    public Logos(JdbcClient db) {
        this.db = db;
    }

    /** symbol -> URL, only for symbols with a stored non-empty logo. */
    public Map<String, URI> stored(Collection<String> symbols) {
        Map<String, URI> out = new HashMap<>();
        if (symbols.isEmpty()) return out;
        List<String> keys = List.copyOf(symbols);
        String marks = String.join(",", java.util.Collections.nCopies(keys.size(), "?"));
        db.sql("SELECT cache_key, payload FROM market_cache WHERE resource = 'logo' AND cache_key IN (" + marks + ")")
                .params(keys.toArray()).query((rs, i) -> Map.entry(rs.getString(1), rs.getString(2))).list().forEach(e -> {
                    try {
                        String url = json.readValue(e.getValue(), String.class);
                        if (url != null && !url.isBlank()) out.put(e.getKey(), URI.create(url));
                    } catch (Exception ignored) { // a malformed stored value just means no logo
                    }
                });
        return out;
    }
}
