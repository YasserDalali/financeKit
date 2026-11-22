package com.finrisk.marketdata;

import java.time.Instant;

/** A market-data answer with where it came from, when it was fetched, and whether it is a stale fallback. */
public record Sourced<T>(T value, String source, Instant fetchedAt, boolean stale) {}
