package com.finrisk.marketdata;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Market intelligence: insiders, institutions, filings, analyst ratings, earnings dates. */
public interface SignalsData {
    Optional<Sourced<List<InsiderTrade>>> insiders(String symbol);

    Optional<Sourced<List<Holder>>> institutional(String symbol);

    Optional<Sourced<List<Filing>>> filings(String symbol);

    Optional<Sourced<List<Trend>>> recommendations(String symbol);

    Optional<Sourced<Earnings>> nextEarnings(String symbol);

    record InsiderTrade(String insider, LocalDate date, String code, double shares, boolean acquired, Double price, Double sharesAfter, String role) {}

    record Holder(String holder, long shares, LocalDate reportDate, Double valueUsd) {}

    record Filing(String form, LocalDate filed, String accession, String url, LocalDate periodOfReport) {}

    record Trend(String month, int strongBuy, int buy, int hold, int sell, int strongSell) {}

    /** timing is bmo, amc or null. */
    record Earnings(LocalDate date, String timing) {}
}
