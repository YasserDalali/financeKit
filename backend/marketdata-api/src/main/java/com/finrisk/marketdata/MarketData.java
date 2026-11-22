package com.finrisk.marketdata;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * The Data port. Risk and Valuation depend on this and nothing else about market data.
 * No method throws: "nothing available" is an empty list, an empty Optional, or
 * {@link CompanyProfile#unknown(String)}.
 */
public interface MarketData {

    /** Daily closes, newest first. */
    List<PricePoint> fetchDailyPrices(String symbol, int days);

    CompanyProfile fetchProfile(String symbol);

    /** Constituents with weights as fractions. */
    List<EtfHolding> fetchEtfHoldings(String etfSymbol);

    Optional<Quote> fetchQuote(String symbol);

    Optional<Fundamentals> fetchFundamentals(String symbol);

    Optional<BigDecimal> fetchMetric(String symbol, ValuationMetric metric);

    /** Companies comparable to the given ticker. */
    List<Peer> fetchPeers(String symbol, int limit);
}
