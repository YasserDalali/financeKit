package com.finrisk.marketdata;

import java.util.Arrays;

public enum ValuationMetric {
    PE, PB, PS, EV_EBITDA;

    public static ValuationMetric parse(String raw) {
        if (raw != null) {
            for (ValuationMetric m : values()) {
                if (m.name().equalsIgnoreCase(raw.trim())) {
                    return m;
                }
            }
        }
        throw new IllegalArgumentException(
                "Unknown metric '" + raw + "'; expected one of " + Arrays.toString(values()));
    }
}
