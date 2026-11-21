package com.finrisk.marketdata;

import com.finrisk.marketdata.fmp.FmpSource;
import com.finrisk.marketdata.source.HttpFetcher;
import com.finrisk.marketdata.source.JdkHttpFetcher;
import com.finrisk.marketdata.source.MarketDataSource;
import com.finrisk.marketdata.yahoo.YahooSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Builds the one MarketData bean the rest of the app sees: cache -> failover -> sources. */
@Configuration
@EnableConfigurationProperties(MarketDataProperties.class)
public class MarketDataConfiguration {

    @Bean
    MarketData marketData(MarketDataProperties properties) {
        return build(properties, JdkHttpFetcher::new, Clock.systemUTC());
    }

    static MarketData build(MarketDataProperties properties, Supplier<HttpFetcher> fetchers, Clock clock) {
        List<MarketDataSource> sources = new ArrayList<>();
        for (String name : properties.sources()) {
            switch (name.trim().toLowerCase()) {
                case "fmp" -> sources.add(new FmpSource(
                        properties.fmp().apiKey(), properties.fmp().baseUrl(), fetchers.get(), clock));
                case "yahoo" -> {
                    if (properties.yahoo().enabled()) {
                        sources.add(new YahooSource(fetchers.get(), clock));
                    }
                }
                default -> throw new IllegalArgumentException("Unknown market data source: " + name);
            }
        }
        return new CachingMarketData(new FailoverMarketData(sources), CachingMarketData.Ttls.defaults());
    }
}
