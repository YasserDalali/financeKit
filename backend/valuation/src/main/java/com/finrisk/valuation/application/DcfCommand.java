package com.finrisk.valuation.application;

import com.finrisk.valuation.domain.GrowthStage;

import java.util.List;

/**
 * {@code stages} wins when given; otherwise one stage of {@code projectionYears} at {@code growthRate}
 * (default 0). {@code fcf} and {@code sharesOutstanding} are looked up when null.
 */
public record DcfCommand(
        String ticker,
        Double fcf,
        Double sharesOutstanding,
        Double growthRate,
        int projectionYears,
        List<GrowthStage> stages,
        double discountRate,
        double terminalGrowthRate) {}
