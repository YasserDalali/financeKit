package com.finrisk.valuation.domain;

/**
 * {@code dividendPerShare} is the latest annual dividend (D0). Give both {@code highGrowthYears} and
 * {@code highGrowthRate} for a two-stage model, or neither for Gordon growth.
 */
public record DdmInput(
        double dividendPerShare,
        double discountRate,
        double terminalGrowthRate,
        Integer highGrowthYears,
        Double highGrowthRate,
        Double price) {

    public DdmInput {
        if (!(dividendPerShare > 0)) {
            throw new IllegalArgumentException("dividendPerShare must be positive");
        }
        Rates.requireDiscountAboveTerminal(discountRate, terminalGrowthRate);
        if ((highGrowthYears == null) != (highGrowthRate == null)) {
            throw new IllegalArgumentException("highGrowthYears and highGrowthRate must be provided together");
        }
        if (highGrowthYears != null && (highGrowthYears < 1 || highGrowthYears > 100)) {
            throw new IllegalArgumentException("highGrowthYears must be between 1 and 100");
        }
    }
}
