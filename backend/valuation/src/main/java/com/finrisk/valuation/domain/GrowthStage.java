package com.finrisk.valuation.domain;

/** {@code years} of cash-flow growth at {@code rate} (0.10 = 10%). */
public record GrowthStage(int years, double rate) {

    public GrowthStage {
        if (years < 1 || years > 100) {
            throw new IllegalArgumentException("stage years must be between 1 and 100");
        }
    }
}
