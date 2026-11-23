package com.finrisk.app.portfolio;

import com.finrisk.app.securities.SeedUniverse;
import com.finrisk.app.web.ApiException;
import com.finrisk.app.web.Sql;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.PriceData.Close;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Builds a randomized test portfolio from the tracked universe so the app can be tried without a brokerage link.
 * Trades use the real closing price of a random day in the last year; the account is marked source = SAMPLE.
 */
@Component
public class SamplePortfolio {
    private static final int MIN_POSITIONS = 4;

    private final JdbcClient db;
    private final PriceData prices;
    private final Random random;

    @org.springframework.beans.factory.annotation.Autowired
    public SamplePortfolio(JdbcClient db, PriceData prices) {
        this(db, prices, new SecureRandom());
    }

    SamplePortfolio(JdbcClient db, PriceData prices, Random random) {
        this.db = db;
        this.prices = prices;
        this.random = random;
    }

    /** Returns the new account id. Runs inside the caller's transaction. */
    public long create(long userId) {
        List<String> universe = new ArrayList<>(SeedUniverse.load().keySet());
        Collections.shuffle(universe, random);
        int target = 6 + random.nextInt(5); // 6 to 10 positions
        LocalDate today = LocalDate.now();
        record Trade(String symbol, int quantity, double price, LocalDate date) {}
        List<Trade> trades = new ArrayList<>();
        for (String symbol : universe) {
            if (trades.size() >= target) break;
            List<Close> closes = prices.daily(symbol, today.minusDays(365), null).map(s -> s.value()).orElse(List.of());
            List<Close> eligible = closes.stream().filter(c -> c.date().isBefore(today.minusDays(10))).toList();
            if (eligible.size() < 30) continue; // no stored history for this symbol
            Close buy = eligible.get(random.nextInt(eligible.size()));
            double budget = 2000 + random.nextInt(8001); // 2k to 10k per position
            int quantity = Math.max(1, (int) Math.round(budget / buy.value()));
            trades.add(new Trade(symbol, quantity, buy.value(), buy.date()));
        }
        if (trades.size() < MIN_POSITIONS) throw ApiException.unavailable("Too few symbols have stored prices to build a sample portfolio");
        double invested = trades.stream().mapToDouble(t -> t.quantity() * t.price()).sum();
        BigDecimal cash = BigDecimal.valueOf(invested * (0.02 + random.nextDouble() * 0.08)).setScale(2, RoundingMode.HALF_UP);
        long account = Sql.insert(db, "INSERT INTO accounts(user_id, account_name, cash_balance, source) VALUES (?,?,?,?)", userId, "Sample portfolio", cash, "SAMPLE");
        for (Trade t : trades) {
            BigDecimal price = BigDecimal.valueOf(t.price()).setScale(4, RoundingMode.HALF_UP);
            db.sql("INSERT INTO transactions(account_id, symbol, transaction_type, quantity, unit_price, total_amount, transaction_date, external_id) VALUES (?,?,?,?,?,?,?,?)")
                    .params(account, t.symbol(), "BUY", t.quantity(), price, price.multiply(BigDecimal.valueOf(t.quantity())),
                            t.date().atTime(15, 30).atOffset(ZoneOffset.UTC), "sample-" + t.symbol()).update();
        }
        return account;
    }
}
