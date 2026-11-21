package com.finrisk.valuation.domain;

/** Everything except {@code fairValue} is null when no usable price is known. */
public record LynchResult(double fairValue, Double pe, Double peg, Double lynchRatio, Double upside) {}
