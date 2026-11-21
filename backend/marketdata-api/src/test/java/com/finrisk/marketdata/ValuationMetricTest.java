package com.finrisk.marketdata;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValuationMetricTest {

    @Test
    void parseIsCaseInsensitiveAndTrims() {
        assertThat(ValuationMetric.parse("ev_ebitda")).isEqualTo(ValuationMetric.EV_EBITDA);
        assertThat(ValuationMetric.parse(" pe ")).isEqualTo(ValuationMetric.PE);
    }

    @Test
    void parseRejectsUnknownValuesAndListsTheValidOnes() {
        assertThatThrownBy(() -> ValuationMetric.parse("roe"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("roe")
                .hasMessageContaining("EV_EBITDA");
        assertThatThrownBy(() -> ValuationMetric.parse(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
