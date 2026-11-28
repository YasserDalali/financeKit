package com.finrisk.marketdata;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Reported financial statements. Ratios are computed by the domain from these plus prices. */
public interface FundamentalsData {
    /** Newest first. periodType is ANNUAL or QUARTER. Items use the spec's LineItem names. */
    Optional<Sourced<List<Statement>>> statements(String symbol, String periodType, int years);

    record Statement(LocalDate periodEnd, String periodType, LocalDate filed, Map<String, Double> items) {}
}
