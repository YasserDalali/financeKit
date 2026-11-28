package com.finrisk.marketdata.source;

import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.Peer;
import com.finrisk.marketdata.PricePoint;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * One vendor. Empty result = "this source has no data for that" (unknown symbol, unsupported capability).
 * {@link SourceUnavailableException} = "this source is broken right now"; the failover tries the next source.
 */
public interface MarketDataSource {

    String name();

    /** False when the source is not configured (for example, no API key). Unavailable sources are skipped. */
    boolean available();

    default List<PricePoint> dailyPrices(String symbol, int days) { return List.of(); }

    default Optional<CompanyProfile> profile(String symbol) { return Optional.empty(); }

    default Optional<Quote> quote(String symbol) { return Optional.empty(); }

    default List<EtfHolding> etfHoldings(String etfSymbol) { return List.of(); }

    default Optional<Fundamentals> fundamentals(String symbol) { return Optional.empty(); }

    default Optional<BigDecimal> metric(String symbol, ValuationMetric metric) { return Optional.empty(); }

    default List<Peer> peers(String sector, int limit) { return List.of(); }
}
