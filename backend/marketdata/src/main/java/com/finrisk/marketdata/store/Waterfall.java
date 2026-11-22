package com.finrisk.marketdata.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.marketdata.Sourced;
import com.finrisk.marketdata.source.SourceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Read order for one resource and key:
 * 1. stored copy inside its fresh TTL;
 * 2. stored copy past the TTL but inside max stale: served now with stale=true, refreshed in the background;
 * 3. live layers in order, first non-empty answer wins and is stored;
 * 4. stored copy up to max stale, flagged stale; else empty.
 * Layers never mix: one answer comes from one layer. A layer that throws SourceUnavailableException is skipped.
 */
public class Waterfall {
    private static final Logger log = LoggerFactory.getLogger(Waterfall.class);

    /** One source for one resource. call returns empty for "no data for this key". */
    public record Layer<T>(String source, boolean available, Supplier<Optional<T>> call) {}

    /** How long a value stays fresh, how old it may be served as a fallback, and whether its terms allow storing. */
    public record Policy(Duration fresh, Duration maxStale, boolean storable) {
        public static Policy of(Duration fresh, Duration maxStale) { return new Policy(fresh, maxStale, true); }
        public static final Policy LIVE_ONLY = new Policy(Duration.ZERO, Duration.ZERO, false);
    }

    private final MarketStore store;
    private final ObjectMapper json;
    private final Clock clock;
    private final ExecutorService refresh = Executors.newFixedThreadPool(2); // ponytail: 2 threads, the design's bound
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    public Waterfall(MarketStore store, ObjectMapper json, Clock clock) {
        this.store = store;
        this.json = json;
        this.clock = clock;
    }

    public <T> Optional<Sourced<T>> get(String resource, String key, Policy policy, TypeReference<T> type, List<Layer<T>> layers) {
        Instant now = clock.instant();
        Optional<MarketStore.Row> stored = policy.storable() ? store.get(resource, key) : Optional.empty();
        if (stored.isPresent()) {
            Duration age = Duration.between(stored.get().fetchedAt(), now);
            if (age.compareTo(policy.fresh()) <= 0) return Optional.of(decode(stored.get(), type, false));
            if (age.compareTo(policy.maxStale()) <= 0) {
                String flight = resource + "|" + key;
                if (inFlight.add(flight)) {
                    refresh.submit(() -> {
                        try { live(resource, key, policy, layers); } finally { inFlight.remove(flight); }
                    });
                }
                return Optional.of(decode(stored.get(), type, true));
            }
        }
        Optional<Sourced<T>> fresh = live(resource, key, policy, layers);
        if (fresh.isPresent()) return fresh;
        return stored.filter(r -> Duration.between(r.fetchedAt(), now).compareTo(policy.maxStale()) <= 0)
                .map(r -> decode(r, type, true));
    }

    private <T> Optional<Sourced<T>> live(String resource, String key, Policy policy, List<Layer<T>> layers) {
        for (Layer<T> layer : layers) {
            if (!layer.available()) continue;
            try {
                Optional<T> value = layer.call().get();
                if (value.isPresent() && !(value.get() instanceof List<?> l && l.isEmpty())) {
                    Instant at = clock.instant();
                    if (policy.storable()) store.put(resource, key, json.writeValueAsString(value.get()), layer.source(), at);
                    return Optional.of(new Sourced<>(value.get(), layer.source(), at, false));
                }
            } catch (SourceUnavailableException e) {
                log.warn("{} unavailable for {} {}: {}", layer.source(), resource, key, e.getMessage());
            } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException e) {
                log.warn("{} failed for {} {}: {}", layer.source(), resource, key, e.toString());
            }
        }
        return Optional.empty();
    }

    private <T> Sourced<T> decode(MarketStore.Row row, TypeReference<T> type, boolean stale) {
        try {
            return new Sourced<>(json.readValue(row.payload(), type), row.source(), row.fetchedAt(), stale);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Corrupt stored market data", e);
        }
    }
}
