package com.finrisk.marketdata;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CachingMarketDataTest {

    private final MarketData delegate = mock(MarketData.class);
    private CachingMarketData cached;

    @BeforeEach
    void setUp() {
        cached = new CachingMarketData(delegate, CachingMarketData.Ttls.defaults());
    }

    @Test
    void repeatedPriceRequestsHitTheDelegateOnce() {
        List<PricePoint> prices = List.of(new PricePoint(LocalDate.of(2024, 6, 28), new BigDecimal("1")));
        when(delegate.fetchDailyPrices("AAPL", 30)).thenReturn(prices);

        assertThat(cached.fetchDailyPrices("AAPL", 30)).isEqualTo(prices);
        assertThat(cached.fetchDailyPrices("aapl ", 30)).isEqualTo(prices);

        verify(delegate, times(1)).fetchDailyPrices("AAPL", 30);
    }

    @Test
    void differentDayCountsAreDifferentEntries() {
        when(delegate.fetchDailyPrices("AAPL", 30)).thenReturn(List.of(new PricePoint(LocalDate.now(), BigDecimal.ONE)));
        when(delegate.fetchDailyPrices("AAPL", 90)).thenReturn(List.of(new PricePoint(LocalDate.now(), BigDecimal.TEN)));

        cached.fetchDailyPrices("AAPL", 30);
        cached.fetchDailyPrices("AAPL", 90);

        verify(delegate).fetchDailyPrices("AAPL", 30);
        verify(delegate).fetchDailyPrices("AAPL", 90);
    }

    @Test
    void emptyResultsAreNeverCached() {
        when(delegate.fetchDailyPrices("AAPL", 30)).thenReturn(List.of());
        when(delegate.fetchQuote("AAPL")).thenReturn(Optional.empty());
        when(delegate.fetchEtfHoldings("SPY")).thenReturn(List.of());

        cached.fetchDailyPrices("AAPL", 30);
        cached.fetchDailyPrices("AAPL", 30);
        cached.fetchQuote("AAPL");
        cached.fetchQuote("AAPL");
        cached.fetchEtfHoldings("SPY");
        cached.fetchEtfHoldings("SPY");

        verify(delegate, times(2)).fetchDailyPrices("AAPL", 30);
        verify(delegate, times(2)).fetchQuote("AAPL");
        verify(delegate, times(2)).fetchEtfHoldings("SPY");
    }

    @Test
    void unknownProfilesAreNotCachedButKnownOnesAre() {
        CompanyProfile known = new CompanyProfile("AAPL", "Technology", "Consumer Electronics", "Apple Inc.");
        when(delegate.fetchProfile("AAPL")).thenReturn(known);
        when(delegate.fetchProfile("ZZZ")).thenReturn(CompanyProfile.unknown("ZZZ"));

        cached.fetchProfile("AAPL");
        cached.fetchProfile("AAPL");
        cached.fetchProfile("ZZZ");
        cached.fetchProfile("ZZZ");

        verify(delegate, times(1)).fetchProfile("AAPL");
        verify(delegate, times(2)).fetchProfile("ZZZ");
    }

    @Test
    void metricsFundamentalsAndPeersAreCachedWhenPresent() {
        when(delegate.fetchMetric("AAPL", ValuationMetric.PE)).thenReturn(Optional.of(new BigDecimal("28.5")));
        when(delegate.fetchFundamentals("AAPL"))
                .thenReturn(Optional.of(new Fundamentals(BigDecimal.ONE, BigDecimal.TEN, null, null)));
        when(delegate.fetchPeers("Technology", 50)).thenReturn(List.of(new Peer("MSFT", "Microsoft")));

        for (int i = 0; i < 3; i++) {
            cached.fetchMetric("AAPL", ValuationMetric.PE);
            cached.fetchFundamentals("AAPL");
            cached.fetchPeers("Technology", 50);
        }

        verify(delegate, times(1)).fetchMetric("AAPL", ValuationMetric.PE);
        verify(delegate, times(1)).fetchFundamentals("AAPL");
        verify(delegate, times(1)).fetchPeers("Technology", 50);
    }
}
