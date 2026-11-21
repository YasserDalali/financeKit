package com.finrisk.valuation.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class LynchModelTest {

    @Test
    void fairValueIsEpsTimesGrowthPercent() {
        // EPS 5, growth 20%: fair value 100; price 80 => PE 16, PEG 0.8, ratio (20+0)/16 = 1.25, upside 25%
        LynchResult r = LynchModel.compute(new LynchInput(5.0, 0.20, 80.0, 0.0));

        assertThat(r.fairValue()).isCloseTo(100.0, within(1e-9));
        assertThat(r.pe()).isCloseTo(16.0, within(1e-9));
        assertThat(r.peg()).isCloseTo(0.8, within(1e-9));
        assertThat(r.lynchRatio()).isCloseTo(1.25, within(1e-9));
        assertThat(r.upside()).isCloseTo(0.25, within(1e-9));
    }

    @Test
    void dividendYieldRaisesTheLynchRatio() {
        // (20 + 2) / 16 = 1.375
        LynchResult r = LynchModel.compute(new LynchInput(5.0, 0.20, 80.0, 0.02));

        assertThat(r.lynchRatio()).isCloseTo(1.375, within(1e-9));
    }

    @Test
    void withoutAPriceOnlyTheFairValueIsKnown() {
        LynchResult r = LynchModel.compute(new LynchInput(5.0, 0.20, null, 0.0));

        assertThat(r.fairValue()).isCloseTo(100.0, within(1e-9));
        assertThat(r.pe()).isNull();
        assertThat(r.peg()).isNull();
        assertThat(r.lynchRatio()).isNull();
        assertThat(r.upside()).isNull();
    }

    @Test
    void epsAndGrowthMustBePositive() {
        assertThatThrownBy(() -> new LynchInput(0, 0.2, null, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LynchInput(5, 0, null, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
