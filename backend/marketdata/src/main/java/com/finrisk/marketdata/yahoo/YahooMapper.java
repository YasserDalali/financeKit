package com.finrisk.marketdata.yahoo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.PricePoint;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Yahoo's response format to FinRisk's domain types. Yahoo wraps numbers as {"raw": 1.5, "fmt": "1.50"}. */
final class YahooMapper {

    private static final ObjectMapper JSON = new ObjectMapper();

    JsonNode read(String body) throws JsonProcessingException {
        return JSON.readTree(body);
    }

    /** Chart response to closes, newest first. Dates use the exchange's own offset. */
    List<PricePoint> prices(JsonNode root) {
        JsonNode result = root.path("chart").path("result").path(0);
        JsonNode timestamps = result.path("timestamp");
        JsonNode closes = result.path("indicators").path("quote").path(0).path("close");
        int offsetSeconds = result.path("meta").path("gmtoffset").asInt(0);
        List<PricePoint> out = new ArrayList<>();
        for (int i = timestamps.size() - 1; i >= 0; i--) {
            JsonNode close = closes.path(i);
            if (close.isMissingNode() || close.isNull()) continue;
            LocalDate date = Instant.ofEpochSecond(timestamps.get(i).asLong() + offsetSeconds)
                    .atZone(ZoneOffset.UTC).toLocalDate();
            out.add(new PricePoint(date, BigDecimal.valueOf(close.asDouble())));
        }
        return out;
    }

    /** The first quoteSummary result: the container of all modules. */
    JsonNode summary(JsonNode root) {
        return root.path("quoteSummary").path("result").path(0);
    }

    Optional<CompanyProfile> profile(String symbol, JsonNode r) {
        String sector = text(r.path("assetProfile").path("sector"));
        if (sector.isEmpty()) return Optional.empty();
        String industry = text(r.path("assetProfile").path("industry"));
        String name = text(r.path("price").path("longName"));
        if (name.isEmpty()) name = text(r.path("price").path("shortName"));
        return Optional.of(new CompanyProfile(
                symbol, sector, industry.isEmpty() ? "Unknown" : industry, name.isEmpty() ? symbol : name));
    }

    Optional<Quote> quote(String symbol, JsonNode r) {
        BigDecimal price = raw(r.path("price").path("regularMarketPrice"));
        if (price == null) return Optional.empty();
        return Optional.of(new Quote(
                symbol,
                price,
                raw(r.path("defaultKeyStatistics").path("sharesOutstanding")),
                raw(r.path("summaryDetail").path("dividendRate"))));
    }

    Optional<Fundamentals> fundamentals(JsonNode r) {
        BigDecimal fcf = raw(r.path("financialData").path("freeCashflow"));
        BigDecimal shares = raw(r.path("defaultKeyStatistics").path("sharesOutstanding"));
        BigDecimal eps = raw(r.path("defaultKeyStatistics").path("trailingEps"));
        BigDecimal growth = raw(r.path("financialData").path("earningsGrowth"));
        if (fcf == null && shares == null && eps == null && growth == null) return Optional.empty();
        return Optional.of(new Fundamentals(fcf, shares, eps, growth));
    }

    Optional<BigDecimal> metric(JsonNode r, ValuationMetric metric) {
        JsonNode node = switch (metric) {
            case PE -> r.path("summaryDetail").path("trailingPE");
            case PB -> r.path("defaultKeyStatistics").path("priceToBook");
            case PS -> r.path("summaryDetail").path("priceToSalesTrailing12Months");
            case EV_EBITDA -> r.path("defaultKeyStatistics").path("enterpriseToEbitda");
        };
        return Optional.ofNullable(raw(node));
    }

    /** Yahoo publishes only an ETF's top holdings (about ten). Weights are already fractions. */
    List<EtfHolding> etfHoldings(JsonNode r) {
        List<EtfHolding> out = new ArrayList<>();
        for (JsonNode h : r.path("topHoldings").path("holdings")) {
            String symbol = text(h.path("symbol"));
            BigDecimal weight = raw(h.path("holdingPercent"));
            if (symbol.isEmpty() || weight == null) continue;
            String name = text(h.path("holdingName"));
            out.add(new EtfHolding(symbol, name.isEmpty() ? symbol : name, weight));
        }
        return out;
    }

    private static String text(JsonNode n) {
        return n.isMissingNode() || n.isNull() ? "" : n.asText("").trim();
    }

    private static BigDecimal raw(JsonNode n) {
        JsonNode v = n.isObject() ? n.path("raw") : n;
        return v.isNumber() ? v.decimalValue() : null;
    }
}
