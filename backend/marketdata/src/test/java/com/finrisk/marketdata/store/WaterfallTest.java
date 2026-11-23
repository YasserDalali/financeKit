package com.finrisk.marketdata.store;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.marketdata.Sourced;
import com.finrisk.marketdata.source.SourceUnavailableException;
import com.finrisk.marketdata.store.Waterfall.Layer;
import com.finrisk.marketdata.store.Waterfall.Policy;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class WaterfallTest {
    static class MemoryStore extends MarketStore {
        final Map<String, Row> rows = new HashMap<>();
        MemoryStore() { super(null); }
        @Override public Optional<Row> get(String r, String k) { return Optional.ofNullable(rows.get(r + k)); }
        @Override public void put(String r, String k, String p, String s, Instant at) { rows.put(r + k, new Row(p, s, at)); }
    }

    final MemoryStore store = new MemoryStore();
    final Instant now = Instant.parse("2026-11-22T12:00:00Z");
    final Waterfall waterfall = new Waterfall(store, new ObjectMapper(), Clock.fixed(now, ZoneOffset.UTC));
    final Policy policy = Policy.of(Duration.ofDays(1), Duration.ofDays(10));
    final TypeReference<List<Integer>> type = new TypeReference<>() {};

    Layer<List<Integer>> down(String name) { return new Layer<>(name, true, () -> { throw new SourceUnavailableException(name + " down"); }); }
    Layer<List<Integer>> answers(String name, Integer... v) { return new Layer<>(name, true, () -> Optional.of(List.of(v))); }

    @Test
    void theFirstLayerWithDataWinsAndIsStored() {
        Optional<Sourced<List<Integer>>> r = waterfall.get("x", "k", policy, type, List.of(down("a"), new Layer<>("b", true, Optional::empty), answers("c", 1, 2)));
        assertThat(r).get().satisfies(s -> { assertThat(s.source()).isEqualTo("c"); assertThat(s.stale()).isFalse(); assertThat(s.value()).containsExactly(1, 2); });
        assertThat(store.rows).containsKey("xk");
    }

    @Test
    void whenEveryLayerFailsAStoredCopyIsServedStaleUpToMaxStale() {
        store.put("x", "k", "[7]", "c", now.minus(Duration.ofDays(20)));
        assertThat(waterfall.get("x", "k", policy, type, List.of(down("a")))).isEmpty();
        store.put("x", "k", "[7]", "c", now.minus(Duration.ofDays(5)));
        // inside max stale: served at once, stale, while a background refresh runs
        assertThat(waterfall.get("x", "k", policy, type, List.of(down("a")))).get().satisfies(s -> assertThat(s.stale()).isTrue());
    }

    @Test
    void anEmptyAnswerIsStoredSoAFundWithoutALogoIsNotAskedAgainForAYear() {
        int[] calls = {0};
        Waterfall.Layer<String> noLogo = new Waterfall.Layer<>("finnhub", true, () -> { calls[0]++; return Optional.of(""); });
        Policy year = Policy.of(Duration.ofDays(365), Duration.ofDays(3650));
        TypeReference<String> text = new TypeReference<>() {};
        assertThat(waterfall.get("logo", "SPY", year, text, List.of(noLogo))).get().satisfies(s -> assertThat(s.value()).isEmpty());
        assertThat(waterfall.get("logo", "SPY", year, text, List.of(noLogo))).isPresent();
        assertThat(calls[0]).isEqualTo(1);
    }

    @Test
    void liveOnlyDataIsNeverStored() {
        assertThat(waterfall.get("fred", "k", Policy.LIVE_ONLY, type, List.of(answers("fred", 3)))).isPresent();
        assertThat(store.rows).isEmpty();
    }
}
