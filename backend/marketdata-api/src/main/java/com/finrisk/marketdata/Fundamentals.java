package com.finrisk.marketdata;

import java.math.BigDecimal;

/** Latest annual figures. {@code epsGrowth} is a decimal (0.11 = 11%). Every field may be null. */
public record Fundamentals(BigDecimal freeCashFlow, BigDecimal sharesOutstanding, BigDecimal eps, BigDecimal epsGrowth) {}
