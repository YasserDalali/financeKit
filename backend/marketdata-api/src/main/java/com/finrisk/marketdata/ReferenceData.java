package com.finrisk.marketdata;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Who a security is: profile, peers, fund holdings. */
public interface ReferenceData {
    Optional<Sourced<Profile>> profile(String symbol);

    Optional<Sourced<List<Peer>>> peers(String symbol, int limit);

    Optional<Sourced<FundHoldings>> holdings(String fund);

    /** sector uses the spec's Sector enum names; type is STOCK or FUND; domicile is ISO3 or null. */
    record Profile(String symbol, String name, String sector, String type, String industry, String domicile) {}

    record Holding(String symbol, String name, double weight) {}

    /** coverage = sum of weights, so a top-10 list is visibly partial. */
    record FundHoldings(String fund, LocalDate asOf, double coverage, List<Holding> holdings) {}
}
