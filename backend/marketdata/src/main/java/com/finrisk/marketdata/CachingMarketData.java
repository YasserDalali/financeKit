package com.finrisk.marketdata;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** In-process cache in front of any MarketData. Only successful, non-empty answers are cached. */
public final class CachingMarketData implements MarketData {

    public record Ttls(Duration prices, Duration profile, Duration etf, Duration quote, Duration fundamentals, Duration ratios) {
        public static Ttls defaults() {
            return new Ttls(Duration.ofMinutes(15), Duration.ofHours(6), Duration.ofHours(12),
                    Duration.ofMinutes(5), Duration.ofHours(6), Duration.ofHours(1));
        }
    }

    private static final long MAX_ENTRIES = 5_000;

    private final MarketData delegate;
    private final Cache<String, List<PricePoint>> prices;
    private final Cache<String, CompanyProfile> profiles;
    private final Cache<String, List<EtfHolding>> etfs;
    private final Cache<String, Quote> quotes;
    private final Cache<String, Fundamentals> fundamentals;
    private final Cache<String, BigDecimal> metrics;
    private final Cache<String, List<Peer>> peers;

    public CachingMarketData(MarketData delegate, Ttls ttls) {
        this.delegate = delegate;
        this.prices = cache(ttls.prices());
        this.profiles = cache(ttls.profile());
        this.etfs = cache(ttls.etf());
        this.quotes = cache(ttls.quote());
        this.fundamentals = cache(ttls.fundamentals());
        this.metrics = cache(ttls.ratios());
        this.peers = cache(ttls.ratios());
    }

    @Override
    public List<PricePoint> fetchDailyPrices(String symbol, int days) {
        String key = key(symbol) + "|" + days;
        List<PricePoint> hit = prices.getIfPresent(key);
        if (hit != null) return hit;
        List<PricePoint> fresh = delegate.fetchDailyPrices(symbol, days);
        if (!fresh.isEmpty()) prices.put(key, fresh);
        return fresh;
    }

    @Override
    public CompanyProfile fetchProfile(String symbol) {
        String key = key(symbol);
        CompanyProfile hit = profiles.getIfPresent(key);
        if (hit != null) return hit;
        CompanyProfile fresh = delegate.fetchProfile(symbol);
        if (!"Unknown".equals(fresh.sector())) profiles.put(key, fresh);
        return fresh;
    }

    @Override
    public List<EtfHolding> fetchEtfHoldings(String etfSymbol) {
        String key = key(etfSymbol);
        List<EtfHolding> hit = etfs.getIfPresent(key);
        if (hit != null) return hit;
        List<EtfHolding> fresh = delegate.fetchEtfHoldings(etfSymbol);
        if (!fresh.isEmpty()) etfs.put(key, fresh);
        return fresh;
    }

    @Override
    public Optional<Quote> fetchQuote(String symbol) {
        String key = key(symbol);
        Quote hit = quotes.getIfPresent(key);
        if (hit != null) return Optional.of(hit);
        Optional<Quote> fresh = delegate.fetchQuote(symbol);
        fresh.ifPresent(v -> quotes.put(key, v));
        return fresh;
    }

    @Override
    public Optional<Fundamentals> fetchFundamentals(String symbol) {
        String key = key(symbol);
        Fundamentals hit = fundamentals.getIfPresent(key);
        if (hit != null) return Optional.of(hit);
        Optional<Fundamentals> fresh = delegate.fetchFundamentals(symbol);
        fresh.ifPresent(v -> fundamentals.put(key, v));
        return fresh;
    }

    @Override
    public Optional<BigDecimal> fetchMetric(String symbol, ValuationMetric metric) {
        String key = key(symbol) + "|" + metric;
        BigDecimal hit = metrics.getIfPresent(key);
        if (hit != null) return Optional.of(hit);
        Optional<BigDecimal> fresh = delegate.fetchMetric(symbol, metric);
        fresh.ifPresent(v -> metrics.put(key, v));
        return fresh;
    }

    @Override
    public List<Peer> fetchPeers(String sector, int limit) {
        String key = key(sector) + "|" + limit;
        List<Peer> hit = peers.getIfPresent(key);
        if (hit != null) return hit;
        List<Peer> fresh = delegate.fetchPeers(sector, limit);
        if (!fresh.isEmpty()) peers.put(key, fresh);
        return fresh;
    }

    private static <V> Cache<String, V> cache(Duration ttl) {
        return Caffeine.newBuilder().expireAfterWrite(ttl).maximumSize(MAX_ENTRIES).build();
    }

    private static String key(String value) {
        return String.valueOf(value).trim().toUpperCase(Locale.ROOT);
    }
}
