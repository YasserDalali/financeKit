package com.finrisk.marketdata.sources;

import com.finrisk.marketdata.source.SourceUnavailableException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BudgetTest {
    @Test
    void aSpentBudgetMakesTheSourceUnavailable() {
        for (int i = 0; i < 55; i++) Http.spend("finnhub"); // Finnhub: 55 a minute (60 published, kept below)
        assertThatThrownBy(() -> Http.spend("finnhub")).isInstanceOf(SourceUnavailableException.class).hasMessageContaining("minute");
    }
}
