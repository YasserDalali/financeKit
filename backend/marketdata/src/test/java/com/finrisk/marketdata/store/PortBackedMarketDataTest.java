package com.finrisk.marketdata.store;

import com.finrisk.marketdata.*;
import com.finrisk.marketdata.FundamentalsData.Statement;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PortBackedMarketDataTest {
    static <T> Optional<Sourced<T>> s(T v) { return Optional.of(new Sourced<>(v, "fake", Instant.now(), false)); }

    final PriceData prices = new PriceData() {
        public Optional<Sourced<List<Close>>> daily(String symbol, LocalDate from, LocalDate to) { return s(List.of(new Close(LocalDate.now(), 100))); }
        public Optional<Sourced<List<Close>>> riskFree(String t, LocalDate f, LocalDate to) { return Optional.empty(); }
    };
    final FundamentalsData fundamentals = (symbol, period, years) -> s(List.of(
            new Statement(LocalDate.of(2025, 12, 31), "ANNUAL", LocalDate.of(2026, 2, 1), Map.of("EPS_DILUTED", 5.0, "SHARES_DILUTED", 10.0,
                    "REVENUE", 500.0, "EQUITY", 250.0, "OPERATING_INCOME", 80.0, "DEPRECIATION", 20.0, "TOTAL_DEBT", 100.0, "CASH", 50.0,
                    "OPERATING_CASH_FLOW", 90.0, "CAPEX", 30.0)),
            new Statement(LocalDate.of(2023, 12, 31), "ANNUAL", LocalDate.of(2024, 2, 1), Map.of("EPS_DILUTED", 4.0))).subList(0, years == 1 ? 1 : 2));
    final PortBackedMarketData md = new PortBackedMarketData(prices, null, fundamentals);

    @Test
    void metricsComeFromTheLatestCloseAndAnnualStatement() {
        assertThat(md.fetchMetric("X", ValuationMetric.PE)).get().satisfies(v -> assertThat(v.doubleValue()).isEqualTo(20.0));
        assertThat(md.fetchMetric("X", ValuationMetric.PB)).get().satisfies(v -> assertThat(v.doubleValue()).isEqualTo(4.0));   // 1000 / 250
        assertThat(md.fetchMetric("X", ValuationMetric.PS)).get().satisfies(v -> assertThat(v.doubleValue()).isEqualTo(2.0));   // 1000 / 500
        assertThat(md.fetchMetric("X", ValuationMetric.EV_EBITDA)).get().satisfies(v -> assertThat(v.doubleValue()).isEqualTo(10.5)); // 1050 / 100
    }

    @Test
    void fundamentalsDeriveFcfAndEpsGrowth() {
        Fundamentals f = md.fetchFundamentals("X").orElseThrow();
        assertThat(f.freeCashFlow().doubleValue()).isEqualTo(60.0);
        assertThat(f.epsGrowth().doubleValue()).isCloseTo(0.25, within(1e-9)); // 4 -> 5 over one step
    }
}
