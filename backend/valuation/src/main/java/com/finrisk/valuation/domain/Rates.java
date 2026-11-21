package com.finrisk.valuation.domain;

/** Shared rate rules, so the web layer, the service and the models all say the same thing. */
public final class Rates {

    private Rates() {}

    public static void requireDiscountAboveTerminal(double discountRate, double terminalGrowthRate) {
        if (!(discountRate > terminalGrowthRate)) {
            throw new IllegalArgumentException("discountRate must be greater than terminalGrowthRate");
        }
    }
}
