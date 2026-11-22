package com.finrisk.app;

import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.ReferenceData;
import com.finrisk.marketdata.Sourced;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** Deterministic market data for tests: no network. */
@TestConfiguration
public class FakeMarket {
    /** Seeded random walks; AAA moves with SPY, BBB less so. */
    @Bean @Primary
    PriceData fakePrices() {
        return new PriceData() {
            public Optional<Sourced<List<Close>>> daily(String symbol, LocalDate from, LocalDate to) {
                Random spy = new Random(1), own = new Random(symbol.hashCode());
                double link = symbol.equals("SPY") ? 1 : symbol.equals("AAA") ? 0.9 : 0.3, v = 100;
                List<Close> out = new ArrayList<>();
                for (LocalDate d = LocalDate.now().minusYears(10); !d.isAfter(LocalDate.now()); d = d.plusDays(1)) {
                    if (d.getDayOfWeek().getValue() > 5) continue;
                    double m = spy.nextGaussian() * 0.01;
                    v *= 1 + 0.0003 + link * m + (1 - link) * own.nextGaussian() * 0.01;
                    if ((from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to))) out.add(new Close(d, v));
                }
                return Optional.of(new Sourced<>(out, "fake", Instant.now(), false));
            }
            public Optional<Sourced<List<Close>>> riskFree(String tenor, LocalDate from, LocalDate to) { return Optional.empty(); }
        };
    }

    @Bean @Primary
    ReferenceData fakeReference() {
        return new ReferenceData() {
            public Optional<Sourced<Profile>> profile(String s) {
                return Optional.of(new Sourced<>(new Profile(s, s + " Inc", s.startsWith("ETF") ? "UNKNOWN" : "INFORMATION_TECHNOLOGY",
                        s.startsWith("ETF") ? "FUND" : "STOCK", null, "USA"), "fake", Instant.now(), false));
            }
            public Optional<Sourced<List<com.finrisk.marketdata.Peer>>> peers(String s, int l) { return Optional.empty(); }
            public Optional<Sourced<FundHoldings>> holdings(String f) {
                List<Holding> h = f.equals("ETFA") ? List.of(new Holding("AAA", "A", 0.5), new Holding("BBB", "B", 0.5))
                        : List.of(new Holding("AAA", "A", 0.7), new Holding("CCC", "C", 0.3));
                return Optional.of(new Sourced<>(new FundHoldings(f, LocalDate.now(), 1.0, h), "fake", Instant.now(), false));
            }
        };
    }
}
