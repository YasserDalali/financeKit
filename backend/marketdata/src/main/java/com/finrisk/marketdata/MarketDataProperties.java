package com.finrisk.marketdata;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/** {@code marketdata.sources} is the order sources are tried in. */
@ConfigurationProperties(prefix = "marketdata")
public record MarketDataProperties(
        @DefaultValue({"fmp", "yahoo"}) List<String> sources,
        @DefaultValue Fmp fmp,
        @DefaultValue Yahoo yahoo) {

    public record Fmp(
            @DefaultValue("") String apiKey,
            @DefaultValue("https://financialmodelingprep.com/api/v3") String baseUrl) {}

    public record Yahoo(@DefaultValue("true") boolean enabled) {}
}
