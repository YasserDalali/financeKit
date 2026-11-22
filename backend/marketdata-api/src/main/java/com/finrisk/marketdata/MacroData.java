package com.finrisk.marketdata;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Macro, factor, recession and trade series for stress tests. */
public interface MacroData {
    /** seriesId uses the spec's MacroSeriesId names (CPI, UNEMPLOYMENT, ..., WTI). */
    Optional<Sourced<Series>> series(String seriesId);

    /** indicator uses the spec's GlobalIndicator names; annual points dated YYYY-12-31. */
    Optional<Sourced<List<Point>>> country(String iso3, String indicator);

    /** Monthly factor returns as decimals (MKT_RF, SMB, HML, RF), oldest first. */
    Optional<Sourced<List<FactorReturn>>> factors();

    Optional<Sourced<List<Range>>> recessions();

    Optional<Sourced<List<TradeFlow>>> trade(String reporter, String partner, int year, String hs);

    record Point(LocalDate date, double value) {}

    record Series(String id, String unit, String frequency, List<Point> points) {}

    record FactorReturn(LocalDate month, String factor, double value) {}

    record Range(LocalDate start, LocalDate end) {}

    record TradeFlow(int year, String reporter, String partner, String flow, double valueUsd, String hsCode) {}
}
