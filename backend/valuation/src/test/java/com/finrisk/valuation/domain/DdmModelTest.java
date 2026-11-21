package com.finrisk.valuation.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class DdmModelTest {

    @Test
    void gordonGrowthWhenNoHighGrowthStage() {
        // D0 = 2.00, r = 8%, g = 3%: 2.00 * 1.03 / 0.05 = 41.20
        DdmResult r = DdmModel.compute(new DdmInput(2.0, 0.08, 0.03, null, null, 20.0));

        assertThat(r.intrinsicValue()).isCloseTo(41.2, within(1e-9));
        assertThat(r.pvDividends()).isZero();
        assertThat(r.pvTerminal()).isCloseTo(41.2, within(1e-9));
        assertThat(r.upside()).isCloseTo(1.06, within(1e-9));
    }

    @Test
    void twoStageDiscountsTheHighGrowthDividendsThenTheTerminalValue() {
        // D0 = 1, 2 years at 10%: dividends 1.10 and 1.21, each worth 1.00 today; terminal 1.21*1.02/0.08 = 15.4275, pv = 12.75
        DdmResult r = DdmModel.compute(new DdmInput(1.0, 0.10, 0.02, 2, 0.10, null));

        assertThat(r.pvDividends()).isCloseTo(2.0, within(1e-9));
        assertThat(r.pvTerminal()).isCloseTo(12.75, within(1e-9));
        assertThat(r.intrinsicValue()).isCloseTo(14.75, within(1e-9));
        assertThat(r.upside()).isNull();
    }

    @Test
    void validatesItsInputs() {
        assertThatThrownBy(() -> new DdmInput(0, 0.08, 0.03, null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("dividendPerShare");
        assertThatThrownBy(() -> new DdmInput(2, 0.03, 0.03, null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("discountRate");
        assertThatThrownBy(() -> new DdmInput(2, 0.08, 0.03, 2, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("together");
        assertThatThrownBy(() -> new DdmInput(2, 0.08, 0.03, null, 0.1, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("together");
        assertThatThrownBy(() -> new DdmInput(2, 0.08, 0.03, 101, 0.1, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("highGrowthYears");
    }
}
