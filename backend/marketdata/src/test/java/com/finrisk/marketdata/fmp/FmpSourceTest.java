package com.finrisk.marketdata.fmp;

import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.Peer;
import com.finrisk.marketdata.PricePoint;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.marketdata.source.SourceUnavailableException;
import com.finrisk.marketdata.support.FakeHttpFetcher;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FmpSourceTest {

    private static final String KEY = "SECRETKEY";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2024-07-01T12:00:00Z"), ZoneOffset.UTC);

    private final FakeHttpFetcher http = new FakeHttpFetcher();
    private final FmpSource fmp = new FmpSource(KEY, "https://fmp.test/api/v3", http, CLOCK);

    @Test
    void dailyPricesAreParsedNewestFirstAndBadRowsSkipped() {
        http.on("/historical-price-full/AAPL", 200, """
                {"symbol":"AAPL","historical":[
                  {"date":"2024-06-28","close":182.5},
                  {"date":"2024-06-27","close":180.0},
                  {"date":"not-a-date","close":1}]}""");

        List<PricePoint> prices = fmp.dailyPrices("AAPL", 30);

        assertThat(prices).containsExactly(
                new PricePoint(LocalDate.of(2024, 6, 28), new BigDecimal("182.5")),
                new PricePoint(LocalDate.of(2024, 6, 27), new BigDecimal("180.0")));
        assertThat(http.requests.getFirst()).contains("from=2024-06-01").contains("apikey=" + KEY);
    }

    @Test
    void profileMapsSectorIndustryAndName() {
        http.on("/profile/AAPL", 200, """
                [{"symbol":"AAPL","companyName":"Apple Inc.","sector":"Technology","industry":"Consumer Electronics"}]""");

        assertThat(fmp.profile("AAPL"))
                .contains(new CompanyProfile("AAPL", "Technology", "Consumer Electronics", "Apple Inc."));
    }

    @Test
    void profileWithoutSectorIsEmpty() {
        http.on("/profile/SPY", 200, """
                [{"symbol":"SPY","companyName":"SPDR S&P 500","sector":""}]""");

        assertThat(fmp.profile("SPY")).isEmpty();
    }

    @Test
    void quoteDerivesSharesFromMarketCapAndPrice() {
        http.on("/profile/AAPL", 200, """
                [{"symbol":"AAPL","price":200,"mktCap":3000000,"lastDiv":0.96}]""");

        Quote q = fmp.quote("AAPL").orElseThrow();

        assertThat(q.price()).isEqualByComparingTo("200");
        assertThat(q.sharesOutstanding()).isEqualByComparingTo("15000");
        assertThat(q.lastDividend()).isEqualByComparingTo("0.96");
    }

    @Test
    void etfHoldingsConvertPercentToFractionAndSkipBadRows() {
        http.on("/etf-holder/SPY", 200, """
                [{"asset":"AAPL","name":"Apple","weightPercentage":7.1},
                 {"asset":"","name":"Nameless","weightPercentage":1},
                 {"asset":"MSFT","name":"Microsoft","weightPercentage":"oops"}]""");

        assertThat(fmp.etfHoldings("SPY"))
                .containsExactly(new EtfHolding("AAPL", "Apple", new BigDecimal("0.071")));
    }

    @Test
    void metricReadsTheTtmRatioAndIsEmptyWhenAbsent() {
        http.on("/ratios-ttm/AAPL", 200, """
                [{"priceEarningsRatioTTM":28.5,"priceToSalesRatioTTM":null}]""");

        assertThat(fmp.metric("AAPL", ValuationMetric.PE)).contains(new BigDecimal("28.5"));
        assertThat(fmp.metric("AAPL", ValuationMetric.PS)).isEmpty();
        assertThat(fmp.metric("AAPL", ValuationMetric.PB)).isEmpty();
    }

    @Test
    void fundamentalsMergeCashFlowIncomeAndGrowth() {
        http.on("/cash-flow-statement/AAPL", 200, "[{\"freeCashFlow\":99000000000}]")
            .on("/income-statement/AAPL", 200, "[{\"eps\":6.4,\"weightedAverageShsOut\":15000000000}]")
            .on("/financial-growth/AAPL", 200, "[{\"epsgrowth\":0.11}]");

        Fundamentals f = fmp.fundamentals("AAPL").orElseThrow();

        assertThat(f.freeCashFlow()).isEqualByComparingTo("99000000000");
        assertThat(f.sharesOutstanding()).isEqualByComparingTo("15000000000");
        assertThat(f.eps()).isEqualByComparingTo("6.4");
        assertThat(f.epsGrowth()).isEqualByComparingTo("0.11");
    }

    @Test
    void fundamentalsAreEmptyWhenNothingIsReported() {
        http.on("/cash-flow-statement/ZZZ", 200, "[]")
            .on("/income-statement/ZZZ", 200, "[]")
            .on("/financial-growth/ZZZ", 200, "[]");

        assertThat(fmp.fundamentals("ZZZ")).isEmpty();
    }

    @Test
    void peersComeFromTheScreenerForTheSector() {
        http.on("/stock-screener", 200, """
                [{"symbol":"MSFT","companyName":"Microsoft"},{"symbol":"","companyName":"x"},{"symbol":"ORCL","companyName":"Oracle"}]""");

        assertThat(fmp.peers("Technology", 50))
                .containsExactly(new Peer("MSFT", "Microsoft"), new Peer("ORCL", "Oracle"));
        assertThat(http.requests.getFirst()).contains("sector=Technology").contains("limit=50");
    }

    @Test
    void unknownSymbolIs404AndGivesEmpty() {
        http.on("/profile/NOPE", 404, "");

        assertThat(fmp.profile("NOPE")).isEqualTo(Optional.empty());
    }

    @Test
    void vendorLimitMessageInA200BodyIsTreatedAsUnavailableWithoutLeakingTheKey() {
        http.on("/profile/AAPL", 200, "{\"Error Message\":\"Limit Reach. Please upgrade your plan\"}");

        assertThatThrownBy(() -> fmp.profile("AAPL"))
                .isInstanceOf(SourceUnavailableException.class)
                .hasMessageNotContaining(KEY)
                .hasMessageNotContaining("http");
    }

    @Test
    void serverErrorsRateLimitsAndTransportFailuresAreUnavailable() {
        http.on("/profile/A", 500, "")
            .on("/profile/B", 429, "")
            .on("/profile/C", 401, "")
            .failOn("/profile/D", new IOException("connection reset"));

        for (String s : new String[] {"A", "B", "C", "D"}) {
            assertThatThrownBy(() -> fmp.profile(s))
                    .as(s)
                    .isInstanceOf(SourceUnavailableException.class)
                    .hasMessageNotContaining(KEY);
        }
    }

    @Test
    void anyOtherNon200StatusIsUnavailableSoTheFailoverTakesOver() {
        http.on("/profile/E", 400, "")
            .on("/profile/F", 402, "")
            .on("/profile/G", 408, "");

        for (String s : new String[] {"E", "F", "G"}) {
            assertThatThrownBy(() -> fmp.profile(s))
                    .as(s)
                    .isInstanceOf(SourceUnavailableException.class)
                    .hasMessageNotContaining(KEY);
        }
    }

    @Test
    void aBlankKeyMeansNotAvailable() {
        assertThat(new FmpSource("", "https://fmp.test/api/v3", http, CLOCK).available()).isFalse();
        assertThat(fmp.available()).isTrue();
        assertThat(fmp.name()).isEqualTo("fmp");
    }
}
