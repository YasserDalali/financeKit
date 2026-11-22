package com.finrisk.marketdata.yahoo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.PricePoint;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.marketdata.source.HttpFetcher;
import com.finrisk.marketdata.source.HttpFetcher.HttpResult;
import com.finrisk.marketdata.source.MarketDataSource;
import com.finrisk.marketdata.source.SourceUnavailableException;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Yahoo Finance through its public web endpoints, the way the yfinance library does it. Unofficial: Yahoo may
 * change or block these without notice, and its data is not cleared for redistribution. Fallback use only.
 * Prices need no login; the quoteSummary endpoint needs a session cookie plus a "crumb" token.
 */
public final class YahooSource implements MarketDataSource {

    private static final String NAME = "yahoo";
    private static final String COOKIE_URL = "https://fc.yahoo.com";
    private static final String CRUMB_URL = "https://query1.finance.yahoo.com/v1/test/getcrumb";
    private static final String CHART_URL = "https://query1.finance.yahoo.com/v8/finance/chart/";
    private static final String SUMMARY_URL = "https://query1.finance.yahoo.com/v10/finance/quoteSummary/";
    private static final String MODULES =
            "assetProfile,price,summaryDetail,defaultKeyStatistics,financialData,topHoldings";
    private static final Map<String, String> HEADERS = Map.of(
            "User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36",
            "Accept", "application/json");

    private final HttpFetcher http;
    private final Clock clock;
    private final YahooMapper mapper = new YahooMapper();
    private String crumb;

    public YahooSource(HttpFetcher http, Clock clock) {
        this.http = http;
        this.clock = clock;
    }

    @Override public String name() { return NAME; }

    @Override public boolean available() { return true; }

    @Override
    public List<PricePoint> dailyPrices(String symbol, int days) {
        long period2 = clock.instant().getEpochSecond();
        long period1 = period2 - days * 86_400L;
        String url = CHART_URL + enc(symbol) + "?period1=" + period1 + "&period2=" + period2 + "&interval=1d";
        return mapper.prices(body(fetch(url)));
    }

    @Override
    public Optional<CompanyProfile> profile(String symbol) {
        return mapper.profile(symbol, summary(symbol));
    }

    @Override
    public Optional<Quote> quote(String symbol) {
        return mapper.quote(symbol, summary(symbol));
    }

    @Override
    public Optional<Fundamentals> fundamentals(String symbol) {
        return mapper.fundamentals(summary(symbol));
    }

    @Override
    public Optional<BigDecimal> metric(String symbol, ValuationMetric metric) {
        return mapper.metric(summary(symbol), metric);
    }

    @Override
    public List<EtfHolding> etfHoldings(String etfSymbol) {
        return mapper.etfHoldings(summary(etfSymbol));
    }

    /** quoteSummary result for the symbol. A rejected crumb is refreshed once and the call retried. */
    private JsonNode summary(String symbol) {
        return summary(symbol, MODULES);
    }

    /** quoteSummary with the given modules (for example institutionOwnership,calendarEvents). Null when unknown. */
    public JsonNode summary(String symbol, String modules) {
        for (int attempt = 0; attempt < 2; attempt++) {
            HttpResult result = fetch(SUMMARY_URL + enc(symbol) + "?modules=" + modules + "&crumb=" + enc(crumb()));
            if (result.status() == 401 || result.status() == 403) {
                forgetCrumb();
                continue;
            }
            return mapper.summary(body(result));
        }
        throw new SourceUnavailableException(NAME + " rejected the session crumb");
    }

    private synchronized String crumb() {
        if (crumb == null) {
            fetch(COOKIE_URL); // sets the session cookie; its 404 body is irrelevant
            HttpResult result = fetch(CRUMB_URL);
            String value = result.body() == null ? "" : result.body().trim();
            if (result.status() != 200 || value.isEmpty() || value.contains("<") || value.length() > 64) {
                throw new SourceUnavailableException(NAME + " could not obtain a session crumb");
            }
            crumb = value;
        }
        return crumb;
    }

    private synchronized void forgetCrumb() {
        crumb = null;
    }

    private HttpResult fetch(String url) {
        try {
            return http.get(url, HEADERS);
        } catch (IOException e) {
            throw new SourceUnavailableException(NAME + " transport error: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceUnavailableException(NAME + " request interrupted");
        }
    }

    /** Parse a 200 body; 404 is "no data"; any other status (throttling, auth, plan or server errors) is unavailable. */
    private JsonNode body(HttpResult result) {
        int status = result.status();
        if (status == 404) return MissingNode.getInstance();
        if (status != 200) throw new SourceUnavailableException(NAME + " HTTP " + status);
        try {
            return mapper.read(result.body());
        } catch (JsonProcessingException e) {
            throw new SourceUnavailableException(NAME + " returned invalid JSON");
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
