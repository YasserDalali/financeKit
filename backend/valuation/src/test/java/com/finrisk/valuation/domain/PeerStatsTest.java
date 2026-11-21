package com.finrisk.valuation.domain;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class PeerStatsTest {

    private static final List<Double> VALUES = List.of(5.0, 10.0, 15.0, 20.0, 25.0, 30.0, 35.0, 40.0, 45.0, 50.0);

    @Test
    void quartilesUseLinearInterpolation() {
        PeerStats.Quartiles q = PeerStats.of(VALUES).quartiles();

        assertThat(q.q1()).isCloseTo(16.25, within(1e-9));
        assertThat(q.median()).isCloseTo(27.5, within(1e-9));
        assertThat(q.q3()).isCloseTo(38.75, within(1e-9));
    }

    @Test
    void signalIsBelowQ1UnderBetweenFairAboveQ3Over() {
        PeerStats stats = PeerStats.of(VALUES);

        assertThat(stats.signal(4)).isEqualTo(ValuationSignal.UNDERVALUED);
        assertThat(stats.signal(27.5)).isEqualTo(ValuationSignal.FAIRLY_VALUED);
        assertThat(stats.signal(50)).isEqualTo(ValuationSignal.OVERVALUED);
    }

    @Test
    void needsAtLeastFourValidValues() {
        assertThatThrownBy(() -> PeerStats.of(List.of(1.0, 2.0, 3.0)))
                .isInstanceOf(InsufficientPeerDataException.class)
                .hasMessageContaining("Not enough peer data");
    }

    @Test
    void nullsAndNaNsAreIgnored() {
        List<Double> mixed = Arrays.asList(null, 5.0, Double.NaN, 10.0, 15.0, 20.0, 25.0, 30.0, 35.0, 40.0);

        assertThat(PeerStats.of(mixed).quartiles().median()).isCloseTo(22.5, within(1e-9));
    }
}
