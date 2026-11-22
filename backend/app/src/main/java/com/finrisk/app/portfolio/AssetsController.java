package com.finrisk.app.portfolio;

import com.finrisk.api.model.*;
import com.finrisk.api.web.AssetsApi;
import com.finrisk.app.web.ApiException;
import com.finrisk.app.web.Paging;
import com.finrisk.app.web.Sql;
import com.finrisk.marketdata.MarketData;
import com.finrisk.marketdata.PricePoint;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The shared asset catalog. Any user reads and adds; only ADMIN overrides a price. */
@RestController
public class AssetsController implements AssetsApi {
    private final JdbcClient db;
    private final MarketData marketData;

    public AssetsController(JdbcClient db, MarketData marketData) {
        this.db = db;
        this.marketData = marketData;
    }

    @Override
    public ResponseEntity<PageOfAssets> listAssets(Integer page, Integer size, List<String> sort, AssetType type, String symbol, String search) {
        Paging p = new Paging(page, size);
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (type != null) { where.append(" AND asset_type = ?"); args.add(type.getValue()); }
        if (symbol != null && !symbol.isBlank()) { where.append(" AND symbol = ?"); args.add(symbol.trim().toUpperCase(Locale.ROOT)); }
        if (search != null && !search.isBlank()) {
            where.append(" AND (LOWER(symbol) LIKE ? OR LOWER(name) LIKE ?)");
            String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            args.add(like);
            args.add(like);
        }
        long total = db.sql("SELECT COUNT(*) FROM assets" + where).params(args).query(Long.class).single();
        String order = Paging.orderBy(sort, Map.of("symbol", "symbol", "name", "name", "currentPrice", "current_price", "createdAt", "created_at"), "symbol");
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(p.size());
        pageArgs.add(p.offset());
        List<AssetResponse> content = db.sql("SELECT * FROM assets" + where + order + " LIMIT ? OFFSET ?").params(pageArgs).query(AssetsController::map).list();
        return ResponseEntity.ok(new PageOfAssets().content(content).page(p.page()).size(p.size()).totalElements(total)
                .totalPages(p.totalPages(total)).first(p.page() == 0).last(p.last(total)));
    }

    @Override
    @Transactional
    public ResponseEntity<AssetResponse> createAsset(AssetCreateRequest req) {
        record Fields(String symbol, String name, String type, Double price, String sector, String exchange, String issuer,
                      Double expenseRatio, Double interestRate, LocalDate maturity, String blockchain, String risk) {}
        Fields f = switch (req) {
            case StockCreateRequest s -> new Fields(s.getSymbol(), s.getName(), "STOCK", s.getCurrentPrice(), s.getSector(), s.getExchange(), null, null, null, null, null, "MEDIUM");
            case EtfCreateRequest e -> new Fields(e.getSymbol(), e.getName(), "ETF", e.getCurrentPrice(), null, null, e.getIssuer(), e.getExpenseRatio(), null, null, null, "LOW");
            case BondCreateRequest b -> new Fields(b.getSymbol(), b.getName(), "BOND", b.getCurrentPrice(), null, null, b.getIssuer(), null, b.getInterestRate(), b.getMaturityDate(), null, "LOW");
            case CryptoCreateRequest c -> new Fields(c.getSymbol(), c.getName(), "CRYPTO", c.getCurrentPrice(), null, null, null, null, null, null, c.getBlockchain(), "VERY_HIGH");
            default -> throw ApiException.invalid("Unknown assetType");
        };
        String symbol = f.symbol().trim().toUpperCase(Locale.ROOT);
        if (f.price() == null || f.price() <= 0) throw ApiException.invalid("currentPrice must be positive");
        if (db.sql("SELECT COUNT(*) FROM assets WHERE symbol = ?").param(symbol).query(Long.class).single() > 0) throw ApiException.conflict("Symbol already exists");
        long id = Sql.insert(db, """
                INSERT INTO assets(symbol, name, asset_type, current_price, default_risk_level, sector, exchange, issuer, expense_ratio, interest_rate, maturity_date, blockchain)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?)""",
                symbol, f.name().trim(), f.type(), BigDecimal.valueOf(f.price()), f.risk(), f.sector(), f.exchange(), f.issuer(),
                f.expenseRatio(), f.interestRate(), f.maturity(), f.blockchain());
        recordPrice(id, f.price(), OffsetDateTime.now());
        return ResponseEntity.status(HttpStatus.CREATED).body(load(id));
    }

    @Override
    public ResponseEntity<AssetResponse> getAsset(Long id) {
        return ResponseEntity.ok(load(id));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ResponseEntity<AssetResponse> updateAssetPrice(Long id, UpdateAssetPriceRequest req) {
        load(id);
        if (req.getPrice() == null || req.getPrice() <= 0) throw ApiException.invalid("price must be positive");
        db.sql("UPDATE assets SET current_price = ? WHERE id = ?").params(BigDecimal.valueOf(req.getPrice()), id).update();
        recordPrice(id, req.getPrice(), OffsetDateTime.now());
        return ResponseEntity.ok(load(id));
    }

    @Override
    public ResponseEntity<PageOfAssetPricePoints> getAssetPriceHistory(Long id, Integer page, Integer size) {
        load(id);
        Paging p = new Paging(page, size);
        long total = db.sql("SELECT COUNT(*) FROM asset_prices WHERE asset_id = ?").param(id).query(Long.class).single();
        List<AssetPricePoint> content = db.sql("SELECT price, recorded_at FROM asset_prices WHERE asset_id = ? ORDER BY recorded_at DESC LIMIT ? OFFSET ?")
                .params(id, p.size(), p.offset())
                .query((rs, i) -> new AssetPricePoint().price(rs.getDouble("price")).currency(Currency.USD)
                        .recordedAt(rs.getObject("recorded_at", OffsetDateTime.class))).list();
        return ResponseEntity.ok(new PageOfAssetPricePoints().content(content).page(p.page()).size(p.size()).totalElements(total)
                .totalPages(p.totalPages(total)).first(p.page() == 0).last(p.last(total)));
    }

    /** Pulls recent daily closes through the market-data port and stores the ones not already recorded. */
    @Override
    @Transactional
    public ResponseEntity<SyncAssetPrices200Response> syncAssetPrices(Long id, Integer days) {
        String symbol = db.sql("SELECT symbol FROM assets WHERE id = ?").param(id).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Asset"));
        List<PricePoint> prices = marketData.fetchDailyPrices(symbol, days);
        if (prices.isEmpty()) throw ApiException.unavailable("No price data for " + symbol);
        int synced = 0;
        for (PricePoint pt : prices) {
            OffsetDateTime at = pt.date().atTime(21, 0).atOffset(ZoneOffset.UTC);
            if (db.sql("SELECT COUNT(*) FROM asset_prices WHERE asset_id = ? AND recorded_at = ?").params(id, at).query(Long.class).single() == 0) {
                recordPrice(id, pt.close().doubleValue(), at);
                synced++;
            }
        }
        PricePoint latest = prices.get(prices.size() - 1);
        db.sql("UPDATE assets SET current_price = ? WHERE id = ?").params(latest.close(), id).update();
        return ResponseEntity.ok(new SyncAssetPrices200Response().synced(synced));
    }

    private void recordPrice(long id, double price, OffsetDateTime at) {
        db.sql("INSERT INTO asset_prices(asset_id, price, recorded_at) VALUES (?,?,?)").params(id, BigDecimal.valueOf(price), at).update();
    }

    private AssetResponse load(long id) {
        return db.sql("SELECT * FROM assets WHERE id = ?").param(id).query(AssetsController::map).optional()
                .orElseThrow(() -> ApiException.notFound("Asset"));
    }

    static AssetResponse map(ResultSet rs, int i) throws SQLException {
        long id = rs.getLong("id");
        String symbol = rs.getString("symbol"), name = rs.getString("name");
        double price = rs.getDouble("current_price");
        RiskLevel risk = RiskLevel.fromValue(rs.getString("default_risk_level"));
        OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
        Double expense = (Double) rs.getObject("expense_ratio", Double.class), rate = rs.getObject("interest_rate", Double.class);
        return switch (rs.getString("asset_type")) {
            case "STOCK" -> new StockResponse().id(id).symbol(symbol).name(name).assetType(AssetType.STOCK).currentPrice(price).currency(Currency.USD)
                    .defaultRiskLevel(risk).createdAt(created).sector(rs.getString("sector")).exchange(rs.getString("exchange"));
            case "ETF" -> new EtfResponse().id(id).symbol(symbol).name(name).assetType(AssetType.ETF).currentPrice(price).currency(Currency.USD)
                    .defaultRiskLevel(risk).createdAt(created).issuer(rs.getString("issuer")).expenseRatio(expense);
            case "BOND" -> new BondResponse().id(id).symbol(symbol).name(name).assetType(AssetType.BOND).currentPrice(price).currency(Currency.USD)
                    .defaultRiskLevel(risk).createdAt(created).interestRate(rate).issuer(rs.getString("issuer"))
                    .maturityDate(rs.getObject("maturity_date", LocalDate.class));
            default -> new CryptoResponse().id(id).symbol(symbol).name(name).assetType(AssetType.CRYPTO).currentPrice(price).currency(Currency.USD)
                    .defaultRiskLevel(risk).createdAt(created).blockchain(rs.getString("blockchain"));
        };
    }
}
