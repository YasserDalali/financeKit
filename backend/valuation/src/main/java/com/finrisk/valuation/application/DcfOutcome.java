package com.finrisk.valuation.application;

import com.finrisk.valuation.domain.DcfResult;

public record DcfOutcome(String ticker, Double price, DcfResult result) {}
