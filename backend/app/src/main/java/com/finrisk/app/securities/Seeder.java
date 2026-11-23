package com.finrisk.app.securities;

import com.finrisk.marketdata.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;

/**
 * One-off live seed: `java -jar finrisk.jar --seed` (run from your machine against the production database).
 * Walks the seed universe and the shared series through the waterfalls, then prints what was filled and from where.
 * Resumable: anything already fresh is skipped, so a rerun continues where a failed run stopped.
 */
@Component
public class Seeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(Seeder.class);
    private static final List<String> COUNTRIES = List.of("USA", "CHN", "DEU", "JPN", "GBR");

    private final PriceData prices;
    private final ReferenceData reference;
    private final FundamentalsData fundamentals;
    private final MacroData macro;
    private final SignalsData signals;
    private final SecuritiesController securities;
    private final ApplicationContext context;
    private final long finnhubPauseMs;

    public Seeder(PriceData prices, ReferenceData reference, FundamentalsData fundamentals, MacroData macro, SignalsData signals,
                  SecuritiesController securities, ApplicationContext context, @Value("${finrisk.seed-pause-ms:4000}") long finnhubPauseMs) {
        this.prices = prices;
        this.reference = reference;
        this.fundamentals = fundamentals;
        this.macro = macro;
        this.signals = signals;
        this.securities = securities;
        this.context = context;
        this.finnhubPauseMs = finnhubPauseMs;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption("seed")) return;
        Map<String, int[]> report = new TreeMap<>(); // resource -> {ok, missing}
        Map<String, Set<String>> sources = new TreeMap<>();
        securities.refreshIfDue();
        for (var e : SeedUniverse.load().entrySet()) {
            String s = e.getKey();
            track(report, sources, "prices", () -> prices.daily(s, LocalDate.now().minusYears(5), null));
            track(report, sources, "profile", () -> reference.profile(s));
            track(report, sources, "logo", () -> reference.logo(s));
            if (e.getValue()) {
                track(report, sources, "fund_holdings", () -> reference.holdings(s));
            } else {
                track(report, sources, "statements_annual", () -> fundamentals.statements(s, "ANNUAL", 10));
                track(report, sources, "statements_quarter", () -> fundamentals.statements(s, "QUARTER", 5));
                track(report, sources, "filings", () -> signals.filings(s));
                track(report, sources, "peers", () -> reference.peers(s, 10));
                track(report, sources, "insiders", () -> signals.insiders(s));
                track(report, sources, "ratings", () -> signals.recommendations(s));
                track(report, sources, "earnings", () -> signals.nextEarnings(s));
                pause(); // Finnhub allows 60 calls a minute and this symbol used up to 4
            }
            log.info("Seeded {}", s);
        }
        for (String id : List.of("CPI", "UNEMPLOYMENT", "REAL_GDP", "FED_FUNDS", "T10Y", "WTI", "BRENT", "NATGAS", "GOLD", "COPPER"))
            track(report, sources, "macro_series", () -> macro.series(id));
        for (String tenor : List.of("M3", "Y2", "Y10")) track(report, sources, "risk_free", () -> prices.riskFree(tenor, null, null));
        for (String c : COUNTRIES) for (String ind : List.of("GDP_GROWTH", "INFLATION", "UNEMPLOYMENT"))
            track(report, sources, "country_series", () -> macro.country(c, ind));
        track(report, sources, "factors", macro::factors);
        track(report, sources, "recessions", macro::recessions);

        StringBuilder sb = new StringBuilder("\nSeed report (resource: filled / missing, sources)\n");
        report.forEach((r, n) -> sb.append(String.format("  %-20s %4d / %-4d %s%n", r, n[0], n[1], sources.getOrDefault(r, Set.of()))));
        log.info(sb.toString());
        System.exit(SpringApplication.exit(context, () -> 0));
    }

    private static void track(Map<String, int[]> report, Map<String, Set<String>> sources, String resource, Supplier<Optional<? extends Sourced<?>>> call) {
        Optional<? extends Sourced<?>> r;
        try { r = call.get(); } catch (RuntimeException e) { r = Optional.empty(); }
        int[] n = report.computeIfAbsent(resource, k -> new int[2]);
        if (r.isPresent()) { n[0]++; sources.computeIfAbsent(resource, k -> new TreeSet<>()).add(r.get().source()); } else n[1]++;
    }

    private void pause() {
        try { Thread.sleep(finnhubPauseMs); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
