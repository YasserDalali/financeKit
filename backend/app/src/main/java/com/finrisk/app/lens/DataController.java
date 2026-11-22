package com.finrisk.app.lens;

import com.finrisk.api.model.BudgetStatus;
import com.finrisk.api.model.DataStatusResponse;
import com.finrisk.api.model.ResourceStatus;
import com.finrisk.api.web.DataApi;
import com.finrisk.marketdata.sources.Http;
import com.finrisk.marketdata.store.MarketDataService;
import com.finrisk.marketdata.store.MarketStore;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/** Admin view of the market-data store and source usage. */
@RestController
public class DataController implements DataApi {
    /** Layer order per stored resource, as built in MarketDataService. */
    private static final Map<String, List<String>> LAYERS = Map.ofEntries(
            Map.entry("prices", List.of("tiingo", "yahoo")), Map.entry("risk_free", List.of("treasury")),
            Map.entry("profile", List.of("sec", "yahoo")), Map.entry("peers", List.of("finnhub")), Map.entry("fund_holdings", List.of("yahoo")),
            Map.entry("statements", List.of("sec")), Map.entry("macro_series", List.of("bls", "nyfed", "treasury", "eia", "fred (live only)")),
            Map.entry("country_series", List.of("worldbank")), Map.entry("factors", List.of("french")), Map.entry("recessions", List.of("nber")),
            Map.entry("trade_flows", List.of("comtrade")), Map.entry("insiders", List.of("finnhub")), Map.entry("institutional", List.of("yahoo")),
            Map.entry("filings", List.of("sec")), Map.entry("ratings", List.of("finnhub")), Map.entry("earnings", List.of("finnhub")));
    /** Published free-tier limits: per minute, per day, per month (0 = none published). */
    private static final Map<String, int[]> LIMITS = Map.of("sec", new int[]{600, 0, 0}, "tiingo", new int[]{0, 1000, 0},
            "finnhub", new int[]{60, 0, 0}, "bls", new int[]{0, 500, 0}, "fred", new int[]{120, 0, 0}, "comtrade", new int[]{0, 500, 0});

    private final JdbcClient db;
    private final MarketDataService service;

    public DataController(JdbcClient db, MarketStore store, MarketDataService service) {
        this.db = db;
        this.service = service;
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DataStatusResponse> getDataStatus() {
        List<ResourceStatus> resources = LAYERS.keySet().stream().sorted().map(r -> {
            OffsetDateTime staleBefore = Instant.now().minus(MarketDataService.freshFor(r)).atOffset(ZoneOffset.UTC);
            long stored = db.sql("SELECT COUNT(*) FROM market_cache WHERE resource = ?").param(r).query(Long.class).single();
            long stale = db.sql("SELECT COUNT(*) FROM market_cache WHERE resource = ? AND fetched_at < ?").params(r, staleBefore).query(Long.class).single();
            OffsetDateTime last = db.sql("SELECT MAX(fetched_at) FROM market_cache WHERE resource = ?").param(r).query(OffsetDateTime.class).optional().orElse(null);
            return new ResourceStatus().resource(r).layers(LAYERS.get(r)).storedKeys(stored).staleKeys(stale).lastSuccess(last);
        }).toList();
        List<BudgetStatus> budgets = service.sourceAvailability().entrySet().stream().filter(Map.Entry::getValue).map(e -> {
            int[] used = Http.USAGE.getOrDefault(e.getKey(), new int[2]), lim = LIMITS.getOrDefault(e.getKey(), new int[3]);
            return new BudgetStatus().source(e.getKey()).usedToday(used[0]).usedThisMonth(used[1]).perMinute(lim[0]).perDay(lim[1]).perMonth(lim[2]);
        }).toList();
        return ResponseEntity.ok(new DataStatusResponse().resources(resources).budgets(budgets));
    }
}
