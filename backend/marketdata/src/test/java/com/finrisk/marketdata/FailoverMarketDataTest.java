package com.finrisk.marketdata;

import com.finrisk.marketdata.source.MarketDataSource;
import com.finrisk.marketdata.source.SourceUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FailoverMarketDataTest {

    private static final List<PricePoint> FMP_PRICES =
            List.of(new PricePoint(LocalDate.of(2024, 6, 28), new BigDecimal("1")));
    private static final List<PricePoint> YAHOO_PRICES =
            List.of(new PricePoint(LocalDate.of(2024, 6, 28), new BigDecimal("2")));

    private final MarketDataSource fmp = mock(MarketDataSource.class);
    private final MarketDataSource yahoo = mock(MarketDataSource.class);
    private FailoverMarketData data;

    @BeforeEach
    void setUp() {
        when(fmp.name()).thenReturn("fmp");
        when(fmp.available()).thenReturn(true);
        when(yahoo.name()).thenReturn("yahoo");
        when(yahoo.available()).thenReturn(true);
        data = new FailoverMarketData(List.of(fmp, yahoo));
    }

    @Test
    void firstSourceWinsWhenItHasData() {
        when(fmp.dailyPrices("AAPL", 30)).thenReturn(FMP_PRICES);

        assertThat(data.fetchDailyPrices("AAPL", 30)).isEqualTo(FMP_PRICES);
        verify(yahoo, never()).dailyPrices(anyString(), anyInt());
    }

    @Test
    void fallsBackWhenThePrimaryIsUnavailable() {
        when(fmp.dailyPrices("AAPL", 30)).thenThrow(new SourceUnavailableException("fmp HTTP 429"));
        when(yahoo.dailyPrices("AAPL", 30)).thenReturn(YAHOO_PRICES);

        assertThat(data.fetchDailyPrices("AAPL", 30)).isEqualTo(YAHOO_PRICES);
    }

    @Test
    void fallsBackWhenThePrimaryHasNoData() {
        when(fmp.dailyPrices("AAPL", 30)).thenReturn(List.of());
        when(yahoo.dailyPrices("AAPL", 30)).thenReturn(YAHOO_PRICES);

        assertThat(data.fetchDailyPrices("AAPL", 30)).isEqualTo(YAHOO_PRICES);
    }

    @Test
    void anUnexpectedRuntimeFailureAlsoFallsBack() {
        when(fmp.dailyPrices("AAPL", 30)).thenThrow(new IllegalStateException("boom"));
        when(yahoo.dailyPrices("AAPL", 30)).thenReturn(YAHOO_PRICES);

        assertThat(data.fetchDailyPrices("AAPL", 30)).isEqualTo(YAHOO_PRICES);
    }

    @Test
    void skipsSourcesThatAreNotAvailable() {
        when(fmp.available()).thenReturn(false);
        when(yahoo.dailyPrices("AAPL", 30)).thenReturn(YAHOO_PRICES);

        assertThat(data.fetchDailyPrices("AAPL", 30)).isEqualTo(YAHOO_PRICES);
        verify(fmp, never()).dailyPrices(anyString(), anyInt());
    }

    @Test
    void safeDefaultsWhenEverySourceFails() {
        when(fmp.profile("ZZZ")).thenThrow(new SourceUnavailableException("down"));
        when(yahoo.profile("ZZZ")).thenThrow(new SourceUnavailableException("down"));

        assertThat(data.fetchProfile("ZZZ")).isEqualTo(CompanyProfile.unknown("ZZZ"));
        assertThat(data.fetchDailyPrices("ZZZ", 5)).isEmpty();
        assertThat(data.fetchEtfHoldings("ZZZ")).isEmpty();
        assertThat(data.fetchQuote("ZZZ")).isEqualTo(Optional.empty());
        assertThat(data.fetchFundamentals("ZZZ")).isEmpty();
        assertThat(data.fetchMetric("ZZZ", ValuationMetric.PE)).isEmpty();
        assertThat(data.fetchPeers("Technology", 5)).isEmpty();
    }

    @Test
    void invalidSymbolsNeverReachAnySource() {
        assertThat(data.fetchDailyPrices("AAPL/../x", 30)).isEmpty();
        assertThat(data.fetchProfile("A B")).isEqualTo(CompanyProfile.unknown("A B"));
        assertThat(data.fetchDailyPrices("AAPL", 0)).isEmpty();

        verifyNoInteractions(yahoo);
        verify(fmp, never()).dailyPrices(anyString(), anyInt());
    }

    @Test
    void symbolsAreNormalizedBeforeTheyReachASource() {
        when(fmp.dailyPrices("AAPL", 30)).thenReturn(FMP_PRICES);

        assertThat(data.fetchDailyPrices("  aapl ", 30)).isEqualTo(FMP_PRICES);
    }

    @Test
    void quoteAndPeersFailOverToo() {
        Quote quote = new Quote("AAPL", new BigDecimal("200"), null, null);
        when(fmp.quote("AAPL")).thenThrow(new SourceUnavailableException("down"));
        when(yahoo.quote("AAPL")).thenReturn(Optional.of(quote));
        when(fmp.peers("Technology", 5)).thenReturn(List.of(new Peer("MSFT", "Microsoft")));

        assertThat(data.fetchQuote("AAPL")).contains(quote);
        assertThat(data.fetchPeers("Technology", 5)).containsExactly(new Peer("MSFT", "Microsoft"));
    }
}
