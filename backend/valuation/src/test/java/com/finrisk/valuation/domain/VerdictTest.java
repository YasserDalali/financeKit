package com.finrisk.valuation.domain;

import org.junit.jupiter.api.Test;

import static com.finrisk.valuation.domain.ValuationSignal.FAIRLY_VALUED;
import static com.finrisk.valuation.domain.ValuationSignal.OVERVALUED;
import static com.finrisk.valuation.domain.ValuationSignal.UNDERVALUED;
import static org.assertj.core.api.Assertions.assertThat;

class VerdictTest {

    @Test
    void combinesPeerSignalWithDcfUpside() {
        assertThat(Verdict.of(UNDERVALUED, 0.20)).isEqualTo(Verdict.STRONG_BUY);
        assertThat(Verdict.of(UNDERVALUED, 0.0)).isEqualTo(Verdict.BUY);
        assertThat(Verdict.of(UNDERVALUED, -0.20)).isEqualTo(Verdict.WEAK_BUY);
        assertThat(Verdict.of(FAIRLY_VALUED, 0.20)).isEqualTo(Verdict.SLIGHT_BUY);
        assertThat(Verdict.of(FAIRLY_VALUED, 0.0)).isEqualTo(Verdict.HOLD);
        assertThat(Verdict.of(FAIRLY_VALUED, -0.20)).isEqualTo(Verdict.SLIGHT_SELL);
        assertThat(Verdict.of(OVERVALUED, 0.20)).isEqualTo(Verdict.WEAK_SELL);
        assertThat(Verdict.of(OVERVALUED, 0.0)).isEqualTo(Verdict.SELL);
        assertThat(Verdict.of(OVERVALUED, -0.20)).isEqualTo(Verdict.STRONG_SELL);
    }

    @Test
    void exactlyTenPercentUpsideIsNotAboveTheThreshold() {
        assertThat(Verdict.of(UNDERVALUED, 0.10)).isEqualTo(Verdict.BUY);
        assertThat(Verdict.of(UNDERVALUED, -0.10)).isEqualTo(Verdict.WEAK_BUY);
    }

    @Test
    void anUnknownUpsideCountsAsZero() {
        assertThat(Verdict.of(FAIRLY_VALUED, null)).isEqualTo(Verdict.HOLD);
    }
}
