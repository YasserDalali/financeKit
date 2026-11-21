package com.finrisk.marketdata;

import java.math.BigDecimal;

/** Price facts valuation needs. Everything except {@code symbol} may be null when the source lacks it. */
public record Quote(String symbol, BigDecimal price, BigDecimal sharesOutstanding, BigDecimal lastDividend) {}
