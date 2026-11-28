package com.finrisk.valuation.domain;

/** {@code growthRate} and {@code dividendYield} are decimals (0.15 = 15%). */
public record LynchInput(double eps, double growthRate, Double price, double dividendYield) {

    public LynchInput {
        if (!(eps > 0)) {
            throw new IllegalArgumentException("eps must be positive");
        }
        if (!(growthRate > 0)) {
            throw new IllegalArgumentException("growthRate must be positive");
        }
    }
}
