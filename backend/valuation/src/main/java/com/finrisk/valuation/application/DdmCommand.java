package com.finrisk.valuation.application;

public record DdmCommand(
        String ticker,
        Double dividendPerShare,
        double discountRate,
        double terminalGrowthRate,
        Integer highGrowthYears,
        Double highGrowthRate) {}
