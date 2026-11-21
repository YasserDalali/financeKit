package com.finrisk.valuation.application;

import com.finrisk.valuation.domain.LynchResult;

public record LynchOutcome(String ticker, Double price, double eps, double growthRate, LynchResult result) {}
