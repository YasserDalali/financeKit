package com.finrisk.valuation.domain;

import java.util.List;

/** Where a value sits among its peers: quartiles with linear interpolation. */
public final class PeerStats {

    public record Quartiles(double q1, double median, double q3) {}

    private static final int MINIMUM_VALUES = 4;

    private final Quartiles quartiles;

    private PeerStats(Quartiles quartiles) {
        this.quartiles = quartiles;
    }

    public static PeerStats of(List<Double> values) {
        double[] sorted = values.stream()
                .filter(v -> v != null && !v.isNaN())
                .mapToDouble(Double::doubleValue)
                .sorted()
                .toArray();
        if (sorted.length < MINIMUM_VALUES) {
            throw new InsufficientPeerDataException(
                    "Not enough peer data: " + sorted.length + " valid values, need at least " + MINIMUM_VALUES);
        }
        return new PeerStats(new Quartiles(quantile(sorted, 0.25), quantile(sorted, 0.5), quantile(sorted, 0.75)));
    }

    public Quartiles quartiles() {
        return quartiles;
    }

    public ValuationSignal signal(double value) {
        if (value < quartiles.q1()) return ValuationSignal.UNDERVALUED;
        if (value > quartiles.q3()) return ValuationSignal.OVERVALUED;
        return ValuationSignal.FAIRLY_VALUED;
    }

    private static double quantile(double[] sorted, double p) {
        double position = p * (sorted.length - 1);
        int low = (int) Math.floor(position);
        int high = (int) Math.ceil(position);
        if (low == high) return sorted[low];
        return sorted[low] + (sorted[high] - sorted[low]) * (position - low);
    }
}
