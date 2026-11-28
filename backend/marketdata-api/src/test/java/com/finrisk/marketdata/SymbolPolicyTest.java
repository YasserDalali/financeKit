package com.finrisk.marketdata;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SymbolPolicyTest {

    @Test
    void acceptsTickersClassSharesCryptoIndexAndFxSymbols() {
        for (String ok : new String[] {"AAPL", "BRK.B", "BTC-USD", "^GSPC", "EURUSD=X", " msft "}) {
            assertThat(SymbolPolicy.isValid(ok)).as(ok).isTrue();
        }
    }

    @Test
    void rejectsNullBlankTooLongAndUnsafeSymbols() {
        for (String bad : new String[] {null, "", "   ", "A".repeat(16), "AAPL/../x", "A B", "AAPL?x=1", "AA&PL"}) {
            assertThat(SymbolPolicy.isValid(bad)).as(String.valueOf(bad)).isFalse();
        }
    }

    @Test
    void normalizeTrimsAndUppercases() {
        assertThat(SymbolPolicy.normalize("  aapl ")).isEqualTo("AAPL");
    }
}
