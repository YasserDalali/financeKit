package com.finrisk.valuation.domain;

/** Peer-relative signal combined with DCF upside. Upside beyond +/-10% moves the call one notch. */
public enum Verdict {
    STRONG_BUY, BUY, WEAK_BUY, SLIGHT_BUY, HOLD, SLIGHT_SELL, WEAK_SELL, SELL, STRONG_SELL;

    private static final double THRESHOLD = 0.10;

    /** A null upside (no price known) counts as zero. */
    public static Verdict of(ValuationSignal signal, Double upside) {
        double u = upside == null ? 0.0 : upside;
        return switch (signal) {
            case UNDERVALUED -> u > THRESHOLD ? STRONG_BUY : u > -THRESHOLD ? BUY : WEAK_BUY;
            case FAIRLY_VALUED -> u > THRESHOLD ? SLIGHT_BUY : u > -THRESHOLD ? HOLD : SLIGHT_SELL;
            case OVERVALUED -> u > THRESHOLD ? WEAK_SELL : u > -THRESHOLD ? SELL : STRONG_SELL;
        };
    }
}
