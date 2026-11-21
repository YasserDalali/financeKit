package com.finrisk.marketdata.fmp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.Peer;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Financial Modeling Prep. Endpoints are the v3 paths used today; change them here if the vendor moves. */
public final class FmpSource implements MarketDataSource {

    private static final String NAME = "fmp";

    private final String apiKey;
    private final String baseUrl;
    private final HttpFetcher http;
    private final Clock clock;
    private final FmpMapper mapper = new FmpMapper();

    public FmpSource(String apiKey, String baseUrl, HttpFetcher http, Clock clock) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.baseUrl = baseUrl;
        this.http = http;
        this.clock = clock;
    }

    @Override public String name() { return NAME; }

    @Override public boolean available() { return !apiKey.isBlank(); }

    @Override
    public List<PricePoint> dailyPrices(String symbol, int days) {
        String from = LocalDate.now(clock).minusDays(days).toString();
        return mapper.prices(json("/historical-price-full/" + enc(symbol), "from=" + from));
    }

    @Override
    public Optional<CompanyProfile> profile(String symbol) {
        return mapper.profile(symbol, json("/profile/" + enc(symbol), ""));
    }

    @Override
    public Optional<Quote> quote(String symbol) {
        return mapper.quote(symbol, json("/profile/" + enc(symbol), ""));
    }

    @Override
    public List<EtfHolding> etfHoldings(String etfSymbol) {
        return mapper.etfHoldings(json("/etf-holder/" + enc(etfSymbol), ""));
    }

    @Override
    public Optional<BigDecimal> metric(String symbol, ValuationMetric metric) {
        return mapper.metric(json("/ratios-ttm/" + enc(symbol), ""), metric);
    }

    @Override
    public List<Peer> peers(String sector, int limit) {
        return mapper.peers(json("/stock-screener",
                "sector=" + enc(sector) + "&exchange=NYSE,NASDAQ&country=US&limit=" + limit));
    }

    @Override
    public Optional<Fundamentals> fundamentals(String symbol) {
        JsonNode cashFlow = json("/cash-flow-statement/" + enc(symbol), "limit=1");
        JsonNode income = json("/income-statement/" + enc(symbol), "limit=1");
        JsonNode growth = json("/financial-growth/" + enc(symbol), "limit=1");
        return mapper.fundamentals(cashFlow, income, growth);
    }

    /** GET and parse. Missing node = unknown symbol. Throws when the source cannot be used. */
    private JsonNode json(String path, String query) {
        String url = baseUrl + path + "?" + (query.isEmpty() ? "" : query + "&") + "apikey=" + enc(apiKey);
        HttpResult result;
        try {
            result = http.get(url, Map.of());
        } catch (IOException e) {
            throw new SourceUnavailableException(NAME + " transport error: " + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SourceUnavailableException(NAME + " request interrupted");
        }
        int status = result.status();
        if (status == 404) return MissingNode.getInstance();
        if (status != 200) {
            // 400, 401, 402 (plan limit), 403, 408, 429, 5xx ...: the source is not usable right now, so fail over
            throw new SourceUnavailableException(NAME + " HTTP " + status);
        }
        try {
            JsonNode node = mapper.read(result.body());
            if (node.has("Error Message")) {
                throw new SourceUnavailableException(NAME + " rejected the request");
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new SourceUnavailableException(NAME + " returned invalid JSON");
        }
    }

    /** Path and query encoding: URLEncoder is form encoding, so '+' becomes %20. */
    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
