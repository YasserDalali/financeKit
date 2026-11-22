package com.finrisk.app.lens;

import com.finrisk.marketdata.FundamentalsData.Statement;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TtmTest {
    static Statement q(String end, String filed, double eps) {
        return new Statement(LocalDate.parse(end), "QUARTER", LocalDate.parse(filed), Map.of("EPS_DILUTED", eps));
    }

    final List<Statement> quarters = List.of(q("2025-12-31", "2026-02-01", 1.5), q("2025-09-30", "2025-11-01", 1.2),
            q("2025-06-30", "2025-08-01", 1.0), q("2025-03-31", "2025-05-01", 0.8), q("2024-12-31", "2025-02-01", 0.7));

    @Test
    void ttmSumsTheFourQuartersKnownAtThatDate() {
        assertThat(MarketController.ttm(quarters, LocalDate.parse("2026-03-01"))).isEqualTo(4.5);
        assertThat(MarketController.ttm(quarters, LocalDate.parse("2025-12-01"))).isEqualTo(3.7); // Q4 2025 not filed yet
        assertThat(MarketController.ttm(quarters, LocalDate.parse("2025-06-01"))).isNull();       // only two quarters known
    }
}
