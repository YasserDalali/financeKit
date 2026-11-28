package com.finrisk.app;

import com.finrisk.marketdata.FundamentalsData;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.ReferenceData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;

/**
 * No cron: a visit wakes the Render instance, and on start this walks the seed universe once in the background.
 * Each read goes through the waterfall, which only calls a source when the stored copy is past its fresh TTL,
 * so the first boot seeds everything and later boots refresh only what is due (weekly data included).
 */
@Component
public class WakeUpRefresh {
    private static final Logger log = LoggerFactory.getLogger(WakeUpRefresh.class);

    private final PriceData prices;
    private final ReferenceData reference;
    private final FundamentalsData fundamentals;
    private final boolean enabled;
    private final boolean directory;
    private final com.finrisk.app.securities.SecuritiesController securities;

    public WakeUpRefresh(PriceData prices, ReferenceData reference, FundamentalsData fundamentals, com.finrisk.app.securities.SecuritiesController securities,
                         @Value("${finrisk.seed-on-start:true}") boolean enabled, @Value("${finrisk.directory-refresh:true}") boolean directory) {
        this.directory = directory;
        this.securities = securities;
        this.prices = prices;
        this.reference = reference;
        this.fundamentals = fundamentals;
        this.enabled = enabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onWake(ApplicationReadyEvent event) {
        if (!directory && !enabled) return;
        if (event.getArgs() != null && java.util.Arrays.asList(event.getArgs()).contains("--seed")) return; // --seed runs its own walk
        Thread t = new Thread(this::refresh, "wake-up-refresh");
        t.setDaemon(true);
        t.start();
    }

    void refresh() {
        try {
            if (directory) securities.refreshIfDue();
        } catch (RuntimeException e) {
            log.warn("Security master refresh failed: {}", e.toString());
        }
        if (!enabled) return; // SEED_ON_START=false skips the seed walk; the ticker directory above always refreshes
        String[] symbols;
        try (InputStream in = WakeUpRefresh.class.getResourceAsStream("/seed-universe.txt")) {
            symbols = Arrays.stream(new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\s+"))
                    .filter(s -> !s.isBlank() && !s.startsWith("#") && s.matches("[A-Z.*]+")).toArray(String[]::new);
        } catch (IOException e) {
            log.warn("Seed universe unreadable: {}", e.toString());
            return;
        }
        int done = 0;
        for (String raw : symbols) {
            boolean fund = raw.endsWith("*");
            String s = fund ? raw.substring(0, raw.length() - 1) : raw;
            try {
                prices.daily(s, LocalDate.now().minusYears(1), null);
                reference.profile(s);
                if (fund) reference.holdings(s);
                else fundamentals.statements(s, "ANNUAL", 10);
                done++;
            } catch (RuntimeException e) {
                log.warn("Wake-up refresh failed for {}: {}", s, e.toString()); // progress is per key, the next wake-up continues
            }
        }
        log.info("Wake-up refresh walked {} of {} seed symbols", done, symbols.length);
    }
}
