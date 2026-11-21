package com.finrisk.valuation.domain;

import java.util.List;

public record DcfInput(
        double fcf,
        double sharesOutstanding,
        List<GrowthStage> stages,
        double discountRate,
        double terminalGrowthRate,
        Double price) {

    public DcfInput {
        if (!(sharesOutstanding > 0)) {
            throw new IllegalArgumentException("sharesOutstanding must be positive");
        }
        if (stages == null || stages.isEmpty()) {
            throw new IllegalArgumentException("at least one growth stage is required");
        }
        Rates.requireDiscountAboveTerminal(discountRate, terminalGrowthRate);
        stages = List.copyOf(stages);
    }
}
