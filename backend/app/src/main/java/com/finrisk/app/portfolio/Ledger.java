package com.finrisk.app.portfolio;

import com.finrisk.app.security.CurrentUser;
import com.finrisk.app.web.ApiException;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.ReferenceData;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Account ownership and holdings derived from the transaction history (average-cost method).
 * There is no asset catalog: name, type and price come from the market-data ports (stored first, live when missing).
 */
@Component
public class Ledger {
    private final JdbcClient db;
    private final PriceData prices;
    private final ReferenceData reference;

    public Ledger(JdbcClient db, PriceData prices, ReferenceData reference) {
        this.db = db;
        this.prices = prices;
        this.reference = reference;
    }

    public record Account(long id, long userId, String accountName, BigDecimal cashBalance, String currency, OffsetDateTime createdAt) {}

    /** assetType uses the spec's AssetType names (STOCK or ETF). */
    public record Position(String symbol, String name, String assetType, int quantity, double avgCost, double currentPrice) {
        public double marketValue() { return quantity * currentPrice; }
        public double costBasis() { return quantity * avgCost; }
    }

    /** The caller's account, or 404 (another user's account looks exactly like a missing one). */
    public Account owned(long accountId) {
        return db.sql("SELECT id, user_id, account_name, cash_balance, currency, created_at FROM accounts WHERE id = ? AND user_id = ?")
                .params(accountId, CurrentUser.id()).query(Account.class).optional()
                .orElseThrow(() -> ApiException.notFound("Account"));
    }

    public List<Position> positions(long accountId) {
        record Row(String symbol, String transactionType, int quantity, double unitPrice) {}
        List<Row> rows = db.sql("SELECT symbol, transaction_type, quantity, unit_price FROM transactions WHERE account_id = ? ORDER BY transaction_date, id")
                .param(accountId).query(Row.class).list();
        Map<String, double[]> book = new LinkedHashMap<>(); // symbol -> {quantity, avgCost, lastTradePrice}
        for (Row r : rows) {
            double[] b = book.computeIfAbsent(r.symbol(), k -> new double[3]);
            if ("BUY".equals(r.transactionType())) {
                b[1] = (b[0] * b[1] + r.quantity() * r.unitPrice()) / (b[0] + r.quantity());
                b[0] += r.quantity();
            } else {
                b[0] -= r.quantity();
            }
            b[2] = r.unitPrice();
        }
        return book.entrySet().stream().filter(e -> e.getValue()[0] > 0).map(e -> {
            String s = e.getKey();
            var profile = reference.profile(s).map(p -> p.value());
            double price = latestClose(s).orElse(e.getValue()[2]); // ponytail: last trade price when no source has a close
            return new Position(s, profile.map(ReferenceData.Profile::name).orElse(s), profile.map(p -> "FUND".equals(p.type()) ? "ETF" : "STOCK").orElse("STOCK"),
                    (int) e.getValue()[0], e.getValue()[1], price);
        }).toList();
    }

    public Optional<Double> latestClose(String symbol) {
        return prices.daily(symbol, LocalDate.now().minusDays(10), null).filter(s -> !s.value().isEmpty())
                .map(s -> s.value().get(s.value().size() - 1).value());
    }

    public int quantityHeld(long accountId, String symbol) {
        return db.sql("SELECT COALESCE(SUM(CASE WHEN transaction_type = 'BUY' THEN quantity ELSE -quantity END), 0) FROM transactions WHERE account_id = ? AND symbol = ?")
                .params(accountId, symbol).query(Integer.class).single();
    }
}
