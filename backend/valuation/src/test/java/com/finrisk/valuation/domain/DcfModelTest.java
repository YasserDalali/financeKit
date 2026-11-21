package com.finrisk.valuation.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class DcfModelTest {

    @Test
    void flatCashFlowsAtTenPercentAreWorthParValue() {
        // pvFcf = 100/1.1 + 100/1.21 = 173.5537; terminal = 100/0.10 = 1000, pv = 1000/1.21 = 826.4463; total 1000; per share (10) = 100
        DcfResult r = DcfModel.compute(new DcfInput(100, 10, List.of(new GrowthStage(2, 0.0)), 0.10, 0.0, 80.0));

        assertThat(r.intrinsicValue()).isCloseTo(100.0, within(1e-9));
        assertThat(r.pvFcf()).isCloseTo(173.5537190082645, within(1e-6));
        assertThat(r.pvTerminal()).isCloseTo(826.4462809917355, within(1e-6));
        assertThat(r.upside()).isCloseTo(0.25, within(1e-9));
    }

    @Test
    void eachStageAppliesItsOwnRateInOrder() {
        // year 1 grows 10% (110), year 2 flat (110): pvFcf = 100 + 90.9091; terminal = 110/0.10 = 1100, pv = 909.0909; total 1100
        DcfResult r = DcfModel.compute(new DcfInput(
                100, 1, List.of(new GrowthStage(1, 0.10), new GrowthStage(1, 0.0)), 0.10, 0.0, null));

        assertThat(r.intrinsicValue()).isCloseTo(1100.0, within(1e-6));
        assertThat(r.upside()).isNull();
    }

    @Test
    void rejectsDiscountRateAtOrBelowTerminalGrowth() {
        assertThatThrownBy(() -> new DcfInput(100, 10, List.of(new GrowthStage(1, 0)), 0.03, 0.03, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("discountRate must be greater than terminalGrowthRate");
    }

    @Test
    void rejectsNonPositiveSharesAndEmptyStages() {
        assertThatThrownBy(() -> new DcfInput(100, 0, List.of(new GrowthStage(1, 0)), 0.10, 0.02, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("sharesOutstanding");
        assertThatThrownBy(() -> new DcfInput(100, 10, List.of(), 0.10, 0.02, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("growth stage");
    }

    @Test
    void stageYearsMustBeBetweenOneAndOneHundred() {
        assertThatThrownBy(() -> new GrowthStage(0, 0.1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GrowthStage(101, 0.1)).isInstanceOf(IllegalArgumentException.class);
    }
}
