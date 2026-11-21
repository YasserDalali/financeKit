package com.finrisk.valuation.domain;

/** Dividend discount model: Gordon growth, or two-stage when a high-growth period is given. */
public final class DdmModel {

    private DdmModel() {}

    public static DdmResult compute(DdmInput in) {
        boolean twoStage = in.highGrowthYears() != null;
        int years = twoStage ? in.highGrowthYears() : 0;
        double growth = twoStage ? in.highGrowthRate() : in.terminalGrowthRate();
        double r = in.discountRate();
        double g = in.terminalGrowthRate();

        double pvDividends = 0;
        double dividend = in.dividendPerShare();
        for (int t = 1; t <= years; t++) {
            dividend *= 1 + growth;
            pvDividends += dividend / Math.pow(1 + r, t);
        }
        double pvTerminal = dividend * (1 + g) / (r - g) / Math.pow(1 + r, years);
        double intrinsic = pvDividends + pvTerminal;
        Double upside = in.price() != null && in.price() > 0 ? (intrinsic - in.price()) / in.price() : null;
        return new DdmResult(intrinsic, pvDividends, pvTerminal, upside);
    }
}
