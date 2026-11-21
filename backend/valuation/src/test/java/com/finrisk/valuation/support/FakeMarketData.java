package com.finrisk.valuation.support;

import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.EtfHolding;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.MarketData;
import com.finrisk.marketdata.Peer;
import com.finrisk.marketdata.PricePoint;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory MarketData for tests. */
public final class FakeMarketData implements MarketData {

    public final Map<String, Quote> quotes = new HashMap<>();
    public final Map<String, Fundamentals> fundamentals = new HashMap<>();
    public final Map<String, CompanyProfile> profiles = new HashMap<>();
    public final List<Peer> peers = new ArrayList<>();
    public final java.util.Set<String> failingMetricSymbols = new java.util.HashSet<>();
    private final Map<String, BigDecimal> metrics = new HashMap<>();

    public FakeMarketData metric(String symbol, ValuationMetric metric, String value) {
        metrics.put(symbol + "|" + metric, new BigDecimal(value));
        return this;
    }

    @Override public List<PricePoint> fetchDailyPrices(String symbol, int days) { return List.of(); }

    @Override public CompanyProfile fetchProfile(String symbol) {
        return profiles.getOrDefault(symbol, CompanyProfile.unknown(symbol));
    }

    @Override public List<EtfHolding> fetchEtfHoldings(String etfSymbol) { return List.of(); }

    @Override public Optional<Quote> fetchQuote(String symbol) { return Optional.ofNullable(quotes.get(symbol)); }

    @Override public Optional<Fundamentals> fetchFundamentals(String symbol) {
        return Optional.ofNullable(fundamentals.get(symbol));
    }

    @Override public Optional<BigDecimal> fetchMetric(String symbol, ValuationMetric metric) {
        if (failingMetricSymbols.contains(symbol)) throw new IllegalStateException("boom");
        return Optional.ofNullable(metrics.get(symbol + "|" + metric));
    }

    @Override public List<Peer> fetchPeers(String sector, int limit) { return peers; }
}
