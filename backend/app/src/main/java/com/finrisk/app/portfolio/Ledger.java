package com.finrisk.app.portfolio;

import com.finrisk.app.security.CurrentUser;
import com.finrisk.app.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Account ownership and holdings derived from the transaction history (average-cost method). */
@Component
public class Ledger {
    private final JdbcClient db;

    public Ledger(JdbcClient db) { this.db = db; }

    public record Account(long id, long userId, String accountName, BigDecimal cashBalance, String currency, OffsetDateTime createdAt) {}

    public record Position(long assetId, String symbol, String name, String assetType, String sector, String riskLevel,
                           int quantity, double avgCost, double currentPrice) {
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
        record Row(long assetId, String transactionType, int quantity, double unitPrice) {}
        List<Row> rows = db.sql("SELECT asset_id, transaction_type, quantity, unit_price FROM transactions WHERE account_id = ? ORDER BY transaction_date, id")
                .param(accountId).query(Row.class).list();
        Map<Long, double[]> book = new LinkedHashMap<>(); // assetId -> {quantity, avgCost}
        for (Row r : rows) {
            double[] b = book.computeIfAbsent(r.assetId(), k -> new double[2]);
            if ("BUY".equals(r.transactionType())) {
                b[1] = (b[0] * b[1] + r.quantity() * r.unitPrice()) / (b[0] + r.quantity());
                b[0] += r.quantity();
            } else {
                b[0] -= r.quantity();
            }
        }
        record AssetRow(long id, String symbol, String name, String assetType, String sector, String defaultRiskLevel, double currentPrice) {}
        return book.entrySet().stream().filter(e -> e.getValue()[0] > 0).map(e -> {
            AssetRow a = db.sql("SELECT id, symbol, name, asset_type, sector, default_risk_level, current_price FROM assets WHERE id = ?")
                    .param(e.getKey()).query(AssetRow.class).single();
            return new Position(a.id(), a.symbol(), a.name(), a.assetType(), a.sector(), a.defaultRiskLevel(),
                    (int) e.getValue()[0], e.getValue()[1], a.currentPrice());
        }).toList();
    }

    public int quantityHeld(long accountId, long assetId) {
        return db.sql("SELECT COALESCE(SUM(CASE WHEN transaction_type = 'BUY' THEN quantity ELSE -quantity END), 0) FROM transactions WHERE account_id = ? AND asset_id = ?")
                .params(accountId, assetId).query(Integer.class).single();
    }
}
