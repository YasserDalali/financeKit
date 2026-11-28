package com.finrisk.valuation.domain;

/** Multi-stage discounted cash flow, per share. */
public final class DcfModel {

    private DcfModel() {}

    public static DcfResult compute(DcfInput in) {
        double pvFcf = 0;
        double current = in.fcf();
        int t = 0;
        for (GrowthStage stage : in.stages()) {
            for (int y = 0; y < stage.years(); y++) {
                t++;
                current *= 1 + stage.rate();
                pvFcf += current / Math.pow(1 + in.discountRate(), t);
            }
        }
        double terminal = current * (1 + in.terminalGrowthRate()) / (in.discountRate() - in.terminalGrowthRate());
        double pvTerminal = terminal / Math.pow(1 + in.discountRate(), t);
        double intrinsic = (pvFcf + pvTerminal) / in.sharesOutstanding();
        Double upside = in.price() != null && in.price() > 0 ? (intrinsic - in.price()) / in.price() : null;
        return new DcfResult(intrinsic, pvTerminal, pvFcf, upside);
    }
}
