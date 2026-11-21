package com.finrisk.valuation.application;

import com.finrisk.valuation.domain.DdmResult;

/** {@code model} is "gordon" or "two-stage". */
public record DdmOutcome(String ticker, Double price, double dividendPerShare, String model, DdmResult result) {}
