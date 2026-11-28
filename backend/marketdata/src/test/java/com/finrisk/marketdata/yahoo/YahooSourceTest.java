package com.finrisk.marketdata.yahoo;

import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.PricePoint;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.marketdata.source.SourceUnavailableException;
import com.finrisk.marketdata.support.FakeHttpFetcher;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YahooSourceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2024-07-01T12:00:00Z"), ZoneOffset.UTC);

    private static final String SUMMARY = """
            {"quoteSummary":{"result":[{
              "assetProfile":{"sector":"Technology","industry":"Consumer Electronics"},
              "price":{"longName":"Apple Inc.","regularMarketPrice":{"raw":200.0,"fmt":"200.00"}},
              "summaryDetail":{"dividendRate":{"raw":0.96},"trailingPE":{"raw":31.5},"priceToSalesTrailing12Months":{"raw":8.2}},
              "defaultKeyStatistics":{"sharesOutstanding":{"raw":15000000000},"trailingEps":{"raw":6.4},
                                      "priceToBook":{"raw":45.1},"enterpriseToEbitda":{"raw":22.0}},
              "financialData":{"freeCashflow":{"raw":99000000000},"earningsGrowth":{"raw":0.11}},
              "topHoldings":{"holdings":[
                {"symbol":"AAPL","holdingName":"Apple Inc.","holdingPercent":{"raw":0.071}},
                {"symbol":"MSFT","holdingName":"Microsoft","holdingPercent":{"raw":0.065}},
                {"symbol":"","holdingPercent":{"raw":0.01}}]}
            }],"error":null}}""";

    private final FakeHttpFetcher http = new FakeHttpFetcher()
            .on("fc.yahoo.com", 404, "")
            .on("/v1/test/getcrumb", 200, "CRUMB123")
            .on("/v10/finance/quoteSummary/AAPL", 200, SUMMARY);
    private final YahooSource yahoo = new YahooSource(http, CLOCK);

    @Test
    void dailyPricesAreNewestFirstAndSkipNullCloses() {
        // 1719581400 = 2024-06-28T13:30Z, 1719667800 = 2024-06-29T13:30Z, 1719754200 = 2024-06-30T13:30Z
        http.on("/v8/finance/chart/AAPL", 200, """
                {"chart":{"result":[{"meta":{"gmtoffset":-14400},
                  "timestamp":[1719581400,1719667800,1719754200],
                  "indicators":{"quote":[{"close":[180.0,null,182.5]}]}}]}}""");

        List<PricePoint> prices = yahoo.dailyPrices("AAPL", 30);

        assertThat(prices).containsExactly(
                new PricePoint(LocalDate.of(2024, 6, 30), new BigDecimal("182.5")),
                new PricePoint(LocalDate.of(2024, 6, 28), new BigDecimal("180.0")));
        assertThat(http.requests.getFirst())
                .contains("period2=1719835200")           // clock now
                .contains("period1=1717243200")           // now - 30 days
                .contains("interval=1d");
    }

    @Test
    void priceDatesUseTheExchangeOffset() {
        // 01:00Z on 06-28 is still 06-27 in New York (offset -4h)
        http.on("/v8/finance/chart/AAPL", 200, """
                {"chart":{"result":[{"meta":{"gmtoffset":-14400},"timestamp":[1719536400],
                  "indicators":{"quote":[{"close":[181.0]}]}}]}}""");

        assertThat(yahoo.dailyPrices("AAPL", 5))
                .containsExactly(new PricePoint(LocalDate.of(2024, 6, 27), new BigDecimal("181.0")));
    }

    @Test
    void profileQuoteFundamentalsAndMetricsComeFromQuoteSummary() {
        assertThat(yahoo.profile("AAPL"))
                .contains(new CompanyProfile("AAPL", "Technology", "Consumer Electronics", "Apple Inc."));

        Quote q = yahoo.quote("AAPL").orElseThrow();
        assertThat(q.price()).isEqualByComparingTo("200.0");
        assertThat(q.sharesOutstanding()).isEqualByComparingTo("15000000000");
        assertThat(q.lastDividend()).isEqualByComparingTo("0.96");

        Fundamentals f = yahoo.fundamentals("AAPL").orElseThrow();
        assertThat(f.freeCashFlow()).isEqualByComparingTo("99000000000");
        assertThat(f.sharesOutstanding()).isEqualByComparingTo("15000000000");
        assertThat(f.eps()).isEqualByComparingTo("6.4");
        assertThat(f.epsGrowth()).isEqualByComparingTo("0.11");

        assertThat(yahoo.metric("AAPL", ValuationMetric.PE).orElseThrow()).isEqualByComparingTo("31.5");
        assertThat(yahoo.metric("AAPL", ValuationMetric.PB).orElseThrow()).isEqualByComparingTo("45.1");
        assertThat(yahoo.metric("AAPL", ValuationMetric.PS).orElseThrow()).isEqualByComparingTo("8.2");
        assertThat(yahoo.metric("AAPL", ValuationMetric.EV_EBITDA).orElseThrow()).isEqualByComparingTo("22.0");
    }

    @Test
    void etfHoldingsAreTheTopHoldingsAsFractions() {
        List<EtfHolding> holdings = yahoo.etfHoldings("AAPL");

        assertThat(holdings).containsExactly(
                new EtfHolding("AAPL", "Apple Inc.", new BigDecimal("0.071")),
                new EtfHolding("MSFT", "Microsoft", new BigDecimal("0.065")));
    }

    @Test
    void profileWithoutSectorIsEmptyAndPeersAreUnsupported() {
        http.on("/v10/finance/quoteSummary/SPY", 200,
                "{\"quoteSummary\":{\"result\":[{\"price\":{\"longName\":\"SPDR\"}}]}}");

        assertThat(yahoo.profile("SPY")).isEmpty();
        assertThat(yahoo.peers("Technology", 50)).isEmpty();
    }

    @Test
    void sessionHandshakeFetchesCookieThenCrumbAndSendsTheCrumb() {
        yahoo.quote("AAPL");

        assertThat(http.requests).hasSize(3);
        assertThat(http.requests.get(0)).contains("fc.yahoo.com");
        assertThat(http.requests.get(1)).contains("/v1/test/getcrumb");
        assertThat(http.requests.get(2)).contains("crumb=CRUMB123").contains("modules=");
    }

    @Test
    void anExpiredCrumbIsRefreshedOnceAndTheCallRetried() {
        FakeHttpFetcher retry = new FakeHttpFetcher()
                .on("fc.yahoo.com", 404, "")
                .on("/v1/test/getcrumb", 200, "CRUMB1")
                .on("/v1/test/getcrumb", 200, "CRUMB2")
                .on("/v10/finance/quoteSummary/AAPL", 401, "")
                .on("/v10/finance/quoteSummary/AAPL", 200, SUMMARY);

        assertThat(new YahooSource(retry, CLOCK).quote("AAPL")).isPresent();
        assertThat(retry.requests.getLast()).contains("crumb=CRUMB2");
    }

    @Test
    void aBadCrumbResponseIsUnavailable() {
        FakeHttpFetcher bad = new FakeHttpFetcher()
                .on("fc.yahoo.com", 404, "")
                .on("/v1/test/getcrumb", 200, "<html>Too Many Requests</html>");

        assertThatThrownBy(() -> new YahooSource(bad, CLOCK).quote("AAPL"))
                .isInstanceOf(SourceUnavailableException.class);
    }

    @Test
    void rateLimitingIsUnavailableAndUnknownSymbolsAreEmpty() {
        http.on("/v8/finance/chart/LIM", 429, "")
            .on("/v8/finance/chart/NOPE", 404, "");

        assertThatThrownBy(() -> yahoo.dailyPrices("LIM", 5)).isInstanceOf(SourceUnavailableException.class);
        assertThat(yahoo.dailyPrices("NOPE", 5)).isEmpty();
    }

    @Test
    void otherNon200StatusesAreUnavailable() {
        http.on("/v8/finance/chart/BAD", 400, "")
            .on("/v8/finance/chart/PAY", 402, "");

        assertThatThrownBy(() -> yahoo.dailyPrices("BAD", 5)).isInstanceOf(SourceUnavailableException.class);
        assertThatThrownBy(() -> yahoo.dailyPrices("PAY", 5)).isInstanceOf(SourceUnavailableException.class);
    }

    @Test
    void isAlwaysAvailableAndNamedYahoo() {
        assertThat(yahoo.available()).isTrue();
        assertThat(yahoo.name()).isEqualTo("yahoo");
    }
}
