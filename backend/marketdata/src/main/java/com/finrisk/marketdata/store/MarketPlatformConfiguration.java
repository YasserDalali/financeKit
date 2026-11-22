package com.finrisk.marketdata.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.finrisk.marketdata.source.JdkHttpFetcher;
import com.finrisk.marketdata.sources.*;
import com.finrisk.marketdata.yahoo.YahooSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Clock;

/** Wires the store, the waterfall and the sources. Keys are optional: a source without one is skipped. */
@Configuration
public class MarketPlatformConfiguration {

    @Bean
    MarketDataService marketDataService(JdbcClient db,
            @Value("${SEC_USER_AGENT:FinRisk personal project admin@example.com}") String secAgent,
            @Value("${TIINGO_API_KEY:}") String tiingo, @Value("${FINNHUB_API_KEY:}") String finnhub,
            @Value("${BLS_API_KEY:}") String bls, @Value("${EIA_API_KEY:}") String eia,
            @Value("${FRED_API_KEY:}") String fred, @Value("${COMTRADE_API_KEY:}") String comtrade,
            @Value("${OPENFIGI_API_KEY:}") String openfigi) {
        ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Http http = new Http(new JdkHttpFetcher());
        Clock clock = Clock.systemUTC();
        return new MarketDataService(new Waterfall(new MarketStore(db), json, clock), new SecSource(http, secAgent), new TiingoSource(http, tiingo),
                new YahooSource(new JdkHttpFetcher(), clock), new FinnhubSource(http, finnhub), new TreasurySource(http),
                new MacroSources(http, bls, eia, fred, comtrade), new NportSource(http, secAgent, openfigi));
    }

    @Bean
    MarketStore marketStore(JdbcClient db) { return new MarketStore(db); }

    /** The valuation port, answered from the same waterfalls and store. */
    @Bean
    com.finrisk.marketdata.MarketData marketData(MarketDataService service) { return new PortBackedMarketData(service, service, service); }
}
