package com.finrisk.marketdata.fmp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.Peer;
import com.finrisk.marketdata.PricePoint;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** FMP's response format to FinRisk's domain types. Pure functions; every bad row is skipped, never thrown. */
final class FmpMapper {

    private static final ObjectMapper JSON = new ObjectMapper();

    JsonNode read(String body) throws JsonProcessingException {
        return JSON.readTree(body);
    }

    List<PricePoint> prices(JsonNode root) {
        List<PricePoint> out = new ArrayList<>();
        for (JsonNode n : root.path("historical")) {
            try {
                out.add(new PricePoint(LocalDate.parse(n.path("date").asText()), new BigDecimal(n.path("close").asText())));
            } catch (RuntimeException skip) {
                // bad row: skip only this row
            }
        }
        return out;
    }

    Optional<CompanyProfile> profile(String symbol, JsonNode root) {
        JsonNode p = first(root);
        String sector = text(p, "sector");
        if (p == null || sector.isEmpty()) return Optional.empty();
        String industry = text(p, "industry");
        String name = text(p, "companyName");
        return Optional.of(new CompanyProfile(
                symbol, sector, industry.isEmpty() ? "Unknown" : industry, name.isEmpty() ? symbol : name));
    }

    Optional<Quote> quote(String symbol, JsonNode root) {
        JsonNode p = first(root);
        BigDecimal price = decimal(p, "price");
        if (price == null) return Optional.empty();
        BigDecimal marketCap = decimal(p, "mktCap");
        BigDecimal shares = marketCap != null && price.signum() > 0
                ? marketCap.divide(price, 0, RoundingMode.HALF_UP) : null;
        return Optional.of(new Quote(symbol, price, shares, decimal(p, "lastDiv")));
    }

    /** FMP's weightPercentage is a percent (7.1 = 7.1%); domain weights are fractions. */
    List<EtfHolding> etfHoldings(JsonNode root) {
        List<EtfHolding> out = new ArrayList<>();
        if (!root.isArray()) return out;
        for (JsonNode n : root) {
            String asset = text(n, "asset");
            BigDecimal percent = decimal(n, "weightPercentage");
            if (asset.isEmpty() || percent == null) continue;
            String name = text(n, "name");
            out.add(new EtfHolding(asset, name.isEmpty() ? asset : name, percent.movePointLeft(2)));
        }
        return out;
    }

    Optional<BigDecimal> metric(JsonNode root, ValuationMetric metric) {
        String field = switch (metric) {
            case PE -> "priceEarningsRatioTTM";
            case PB -> "priceToBookRatioTTM";
            case PS -> "priceToSalesRatioTTM";
            case EV_EBITDA -> "enterpriseValueMultipleTTM";
        };
        return Optional.ofNullable(decimal(first(root), field));
    }

    List<Peer> peers(JsonNode root) {
        List<Peer> out = new ArrayList<>();
        if (!root.isArray()) return out;
        for (JsonNode n : root) {
            String symbol = text(n, "symbol");
            if (!symbol.isEmpty()) out.add(new Peer(symbol, text(n, "companyName")));
        }
        return out;
    }

    Optional<Fundamentals> fundamentals(JsonNode cashFlow, JsonNode income, JsonNode growth) {
        BigDecimal fcf = decimal(first(cashFlow), "freeCashFlow");
        BigDecimal shares = decimal(first(income), "weightedAverageShsOut");
        BigDecimal eps = decimal(first(income), "eps");
        BigDecimal epsGrowth = decimal(first(growth), "epsgrowth");
        if (fcf == null && shares == null && eps == null && epsGrowth == null) return Optional.empty();
        return Optional.of(new Fundamentals(fcf, shares, eps, epsGrowth));
    }

    private static JsonNode first(JsonNode root) {
        return root != null && root.isArray() && !root.isEmpty() ? root.get(0) : null;
    }

    private static String text(JsonNode node, String field) {
        if (node == null) return "";
        JsonNode v = node.path(field);
        return v.isMissingNode() || v.isNull() ? "" : v.asText("").trim();
    }

    private static BigDecimal decimal(JsonNode node, String field) {
        if (node == null) return null;
        JsonNode v = node.path(field);
        if (v.isMissingNode() || v.isNull() || v.asText().isBlank()) return null;
        try {
            return new BigDecimal(v.asText());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
