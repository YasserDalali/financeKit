package com.finrisk.marketdata.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.finrisk.marketdata.PriceData.Close;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Tiingo end-of-day prices, split and dividend adjusted (personal use). 500 unique symbols a month. */
public final class TiingoSource {
    public static final String NAME = "tiingo";
    private final Http http;
    private final String key;

    public TiingoSource(Http http, String key) { this.http = http; this.key = key == null ? "" : key; }

    public boolean available() { return !key.isBlank(); }

    public Optional<List<Close>> daily(String symbol, LocalDate from) {
        JsonNode n = http.json(NAME, "https://api.tiingo.com/tiingo/daily/" + Http.enc(symbol.replace('.', '-')) + "/prices?startDate=" + from,
                Map.of("Authorization", "Token " + key));
        if (n == null || !n.isArray()) return Optional.empty();
        List<Close> out = new ArrayList<>();
        for (JsonNode p : n) out.add(new Close(LocalDate.parse(p.path("date").asText().substring(0, 10)), p.path("adjClose").asDouble()));
        return Optional.of(out);
    }
}
