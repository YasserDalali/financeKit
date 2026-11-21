package com.finrisk.marketdata;

import com.finrisk.marketdata.MarketDataProperties.Fmp;
import com.finrisk.marketdata.MarketDataProperties.Yahoo;
import com.finrisk.marketdata.support.FakeHttpFetcher;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MarketDataConfigurationTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2024-07-01T12:00:00Z"), ZoneOffset.UTC);
    private static final String CHART = """
            {"chart":{"result":[{"meta":{"gmtoffset":0},"timestamp":[1719581400],
              "indicators":{"quote":[{"close":[182.5]}]}}]}}""";

    @Test
    void aBlankFmpKeySkipsFmpAndYahooAnswers() {
        FakeHttpFetcher http = new FakeHttpFetcher().on("/v8/finance/chart/AAPL", 200, CHART); // any FMP call would be unscripted
        MarketDataProperties props = new MarketDataProperties(
                List.of("fmp", "yahoo"), new Fmp("", "https://fmp.test/api/v3"), new Yahoo(true));

        MarketData data = MarketDataConfiguration.build(props, () -> http, CLOCK);

        assertThat(data.fetchDailyPrices("AAPL", 30)).hasSize(1);
        assertThat(http.requests).allMatch(url -> url.contains("yahoo.com"));
    }

    @Test
    void disablingYahooRemovesTheFallback() {
        FakeHttpFetcher http = new FakeHttpFetcher();
        MarketDataProperties props = new MarketDataProperties(
                List.of("fmp", "yahoo"), new Fmp("", "https://fmp.test/api/v3"), new Yahoo(false));

        MarketData data = MarketDataConfiguration.build(props, () -> http, CLOCK);

        assertThat(data.fetchDailyPrices("AAPL", 30)).isEmpty();
        assertThat(http.requests).isEmpty();
    }

    @Test
    void unknownSourceNamesFailFast() {
        MarketDataProperties props = new MarketDataProperties(
                List.of("bloomberg"), new Fmp("", "x"), new Yahoo(true));

        assertThatThrownBy(() -> MarketDataConfiguration.build(props, FakeHttpFetcher::new, CLOCK))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bloomberg");
    }
}
