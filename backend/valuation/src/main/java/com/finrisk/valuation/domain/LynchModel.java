package com.finrisk.valuation.domain;

/** Peter Lynch fair value: a fair P/E equals the growth rate in percent (PEG = 1). */
public final class LynchModel {

    private LynchModel() {}

    public static LynchResult compute(LynchInput in) {
        double growthPercent = in.growthRate() * 100;
        double fairValue = in.eps() * growthPercent;
        Double price = in.price();
        if (price == null || !(price > 0)) {
            return new LynchResult(fairValue, null, null, null, null);
        }
        double pe = price / in.eps();
        return new LynchResult(
                fairValue,
                pe,
                pe / growthPercent,
                (growthPercent + in.dividendYield() * 100) / pe,
                (fairValue - price) / price);
    }
}
