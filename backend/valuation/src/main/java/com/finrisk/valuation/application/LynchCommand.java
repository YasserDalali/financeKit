package com.finrisk.valuation.application;

public record LynchCommand(String ticker, Double eps, Double growthRate, Double dividendPerShare) {}
