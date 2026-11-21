package com.finrisk.marketdata;

import com.finrisk.marketdata.source.MarketDataSource;
import com.finrisk.marketdata.source.SourceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Asks each configured source in order and returns the first answer that has data. A source that is unavailable,
 * throws, or has nothing for the symbol is skipped. Keeps the port's "never throws" contract.
 */
public final class FailoverMarketData implements MarketData {

    private static final Logger log = LoggerFactory.getLogger(FailoverMarketData.class);

    private final List<MarketDataSource> sources;

    public FailoverMarketData(List<MarketDataSource> sources) {
        this.sources = List.copyOf(sources);
    }

    @Override
    public List<PricePoint> fetchDailyPrices(String symbol, int days) {
        if (!SymbolPolicy.isValid(symbol) || days < 1) return List.of();
        String s = SymbolPolicy.normalize(symbol);
        return firstList("dailyPrices", s, src -> src.dailyPrices(s, days));
    }

    @Override
    public CompanyProfile fetchProfile(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return CompanyProfile.unknown(symbol);
        String s = SymbolPolicy.normalize(symbol);
        return first("profile", s, src -> src.profile(s)).orElseGet(() -> CompanyProfile.unknown(s));
    }

    @Override
    public List<EtfHolding> fetchEtfHoldings(String etfSymbol) {
        if (!SymbolPolicy.isValid(etfSymbol)) return List.of();
        String s = SymbolPolicy.normalize(etfSymbol);
        return firstList("etfHoldings", s, src -> src.etfHoldings(s));
    }

    @Override
    public Optional<Quote> fetchQuote(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = SymbolPolicy.normalize(symbol);
        return first("quote", s, src -> src.quote(s));
    }

    @Override
    public Optional<Fundamentals> fetchFundamentals(String symbol) {
        if (!SymbolPolicy.isValid(symbol)) return Optional.empty();
        String s = SymbolPolicy.normalize(symbol);
        return first("fundamentals", s, src -> src.fundamentals(s));
    }

    @Override
    public Optional<BigDecimal> fetchMetric(String symbol, ValuationMetric metric) {
        if (!SymbolPolicy.isValid(symbol) || metric == null) return Optional.empty();
        String s = SymbolPolicy.normalize(symbol);
        return first("metric", s, src -> src.metric(s, metric));
    }

    @Override
    public List<Peer> fetchPeers(String sector, int limit) {
        if (sector == null || sector.isBlank() || limit < 1) return List.of();
        return firstList("peers", sector, src -> src.peers(sector, limit));
    }

    private <T> Optional<T> first(String op, String subject, Function<MarketDataSource, Optional<T>> call) {
        for (MarketDataSource source : sources) {
            if (!source.available()) continue;
            try {
                Optional<T> result = call.apply(source);
                if (result != null && result.isPresent()) return result;
            } catch (RuntimeException e) {
                // Source messages are written without URLs or keys, so SourceUnavailableException may be logged.
                String reason = e instanceof SourceUnavailableException ? e.getMessage() : e.getClass().getSimpleName();
                log.warn("market data source {} failed on {} {}: {}", source.name(), op, subject, reason);
            }
        }
        return Optional.empty();
    }

    private <T> List<T> firstList(String op, String subject, Function<MarketDataSource, List<T>> call) {
        return first(op, subject, source -> {
            List<T> list = call.apply(source);
            return list == null || list.isEmpty() ? Optional.<List<T>>empty() : Optional.of(list);
        }).orElse(List.of());
    }
}
