package com.finrisk.app.lens;

import com.finrisk.api.model.DataNotice;
import com.finrisk.api.model.Freshness;
import com.finrisk.app.web.ApiException;
import com.finrisk.marketdata.Sourced;

import java.time.ZoneOffset;
import java.util.Optional;

/** Small mapping helpers shared by the lens controllers. */
public final class Lens {
    private Lens() {}

    public static Freshness fresh(Sourced<?> s) {
        return new Freshness().source(s.source()).fetchedAt(s.fetchedAt().atOffset(ZoneOffset.UTC)).stale(s.stale());
    }

    /** 503 DATA_UNAVAILABLE when no layer and no stored copy had data. */
    public static <T> Sourced<T> need(Optional<Sourced<T>> value, String what) {
        return value.orElseThrow(() -> ApiException.unavailable("No source had " + what));
    }

    public static DataNotice notice(String symbol, String resource, Optional<? extends Sourced<?>> s) {
        DataNotice n = new DataNotice().symbol(symbol).resource(resource).missing(s.isEmpty()).stale(s.map(Sourced::stale).orElse(false));
        s.ifPresent(v -> n.source(v.source()).fetchedAt(v.fetchedAt().atOffset(ZoneOffset.UTC)));
        return n;
    }

    /** a / b, or null when either is missing or b is zero. */
    public static Double ratio(Double a, Double b) {
        return a == null || b == null || b == 0 ? null : a / b;
    }
}
