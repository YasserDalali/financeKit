package com.finrisk.marketdata;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Prices and rates. Never throws: empty means no source and no stored copy had data. */
public interface PriceData {
    /** Daily closes adjusted for splits and dividends, oldest first. */
    Optional<Sourced<List<Close>>> daily(String symbol, LocalDate from, LocalDate to);

    /** Treasury yield for the tenor (M3, Y2, Y10) as a decimal, oldest first. */
    Optional<Sourced<List<Close>>> riskFree(String tenor, LocalDate from, LocalDate to);

    record Close(LocalDate date, double value) {}
}
