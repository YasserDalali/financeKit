package com.finrisk.app.portfolio;

import com.finrisk.api.model.Currency;
import com.finrisk.api.model.HoldingCreateRequest;
import com.finrisk.api.model.ImportError;
import com.finrisk.api.model.ImportResponse;
import com.finrisk.api.model.TransactionResponse;
import com.finrisk.api.model.TransactionType;
import com.finrisk.app.web.ApiException;
import com.finrisk.app.web.Sql;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.ReferenceData;
import com.finrisk.marketdata.SymbolPolicy;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Manual holdings: one BUY per call, or a CSV of BUY/SELL rows. Cash is never touched. Callers check account ownership first. */
@Component
public class Holdings {
    static final int MAX_ROWS = 5000;
    static final long MAX_BYTES = 1_000_000;

    private final JdbcClient db;
    private final PriceData prices;
    private final ReferenceData reference;

    public Holdings(JdbcClient db, PriceData prices, ReferenceData reference) {
        this.db = db;
        this.prices = prices;
        this.reference = reference;
    }

    public TransactionResponse add(long accountId, HoldingCreateRequest req) {
        String symbol = symbol(req.getSymbol());
        if (!known(List.of(symbol)).contains(symbol)) throw ApiException.notFound("Symbol " + symbol);
        LocalDate date = req.getDate() == null ? LocalDate.now() : req.getDate();
        if (date.isAfter(LocalDate.now())) throw ApiException.invalid("date must not be in the future");
        double price = req.getUnitPrice() != null ? req.getUnitPrice() : closeOn(symbol, date)
                .orElseThrow(() -> ApiException.unavailable("No price for " + symbol + " on " + date + "; give a unitPrice"));
        if (!(price > 0)) throw ApiException.invalid("unitPrice must be positive");
        long id = insert(accountId, symbol, "BUY", req.getQuantity(), price, date, null);
        return new TransactionResponse().id(id).accountId(accountId).symbol(symbol).transactionType(TransactionType.BUY).quantity(req.getQuantity())
                .unitPrice(price).totalAmount(price * req.getQuantity()).currency(Currency.USD).transactionDate(at(date));
    }

    public void remove(long accountId, String symbol) {
        int n = db.sql("DELETE FROM transactions WHERE account_id = ? AND symbol = ?").params(accountId, symbol(symbol)).update();
        if (n == 0) throw ApiException.notFound("Holding");
    }

    record Row(int line, LocalDate date, String symbol, String side, int quantity, double price) {}

    public ImportResponse importCsv(long accountId, MultipartFile file, boolean dryRun) {
        if (file.getSize() > MAX_BYTES) throw ApiException.invalid("File is larger than 1 MB");
        String text;
        try {
            text = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw ApiException.invalid("File could not be read");
        }
        String[] lines = text.replace("﻿", "").split("\\R");
        if (lines.length == 0 || !Arrays.stream(lines[0].split(",", -1)).map(c -> c.trim().toLowerCase(Locale.ROOT)).toList()
                .equals(List.of("date", "symbol", "side", "quantity", "price")))
            throw ApiException.invalid("The first line must be the header: date,symbol,side,quantity,price");
        if (lines.length - 1 > MAX_ROWS) throw ApiException.invalid("More than " + MAX_ROWS + " rows");

        List<ImportError> errors = new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isBlank()) continue;
            try {
                rows.add(parse(i + 1, lines[i]));
            } catch (IllegalArgumentException | DateTimeParseException e) {
                errors.add(new ImportError().row(i + 1).message(e instanceof DateTimeParseException ? "date must be YYYY-MM-DD" : e.getMessage()));
            }
        }
        Set<String> known = known(rows.stream().map(Row::symbol).distinct().toList());
        Map<String, Integer> held = new HashMap<>();
        db.sql("SELECT symbol, SUM(CASE WHEN transaction_type = 'BUY' THEN quantity ELSE -quantity END) FROM transactions WHERE account_id = ? GROUP BY symbol")
                .param(accountId).query((rs, i) -> Map.entry(rs.getString(1), rs.getInt(2))).list().forEach(e -> held.put(e.getKey(), e.getValue()));

        List<Row> good = new ArrayList<>();
        // by date (then file order) so a SELL is checked against what was bought before it
        for (Row r : rows.stream().sorted(Comparator.comparing(Row::date).thenComparingInt(Row::line)).toList()) {
            if (!known.contains(r.symbol())) { errors.add(new ImportError().row(r.line()).message("unknown symbol " + r.symbol())); continue; }
            int qty = held.merge(r.symbol(), "BUY".equals(r.side()) ? r.quantity() : -r.quantity(), Integer::sum);
            if (qty < 0) {
                held.merge(r.symbol(), r.quantity(), Integer::sum); // undo, the row is skipped
                errors.add(new ImportError().row(r.line()).message("sells more " + r.symbol() + " than held on " + r.date()));
                continue;
            }
            good.add(r);
        }
        if (!dryRun) good.forEach(r -> insert(accountId, r.symbol(), r.side(), r.quantity(), r.price(), r.date(), null));
        errors.sort(Comparator.comparingInt(ImportError::getRow));
        return new ImportResponse().imported(good.size()).dryRun(dryRun).errors(errors);
    }

    private static Row parse(int line, String csv) {
        String[] c = csv.split(",", -1);
        if (c.length != 5) throw new IllegalArgumentException("expected 5 columns, found " + c.length);
        LocalDate date = LocalDate.parse(c[0].trim());
        if (date.isAfter(LocalDate.now())) throw new IllegalArgumentException("date is in the future");
        String symbol = symbol(c[1]);
        String side = c[2].trim().toUpperCase(Locale.ROOT);
        if (!side.equals("BUY") && !side.equals("SELL")) throw new IllegalArgumentException("side must be BUY or SELL");
        int quantity;
        double price;
        try {
            quantity = Integer.parseInt(c[3].trim());
            price = Double.parseDouble(c[4].trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("quantity must be a whole number and price a number");
        }
        if (quantity < 1) throw new IllegalArgumentException("quantity must be at least 1");
        if (!(price > 0) || Double.isInfinite(price)) throw new IllegalArgumentException("price must be positive");
        return new Row(line, date, symbol, side, quantity, price);
    }

    private static String symbol(String raw) {
        String s = SymbolPolicy.normalize(raw == null ? "" : raw.trim());
        if (!s.matches("[A-Z0-9.\\-]{1,15}")) throw new IllegalArgumentException("invalid symbol");
        return s;
    }

    /** Symbols in the securities directory; when the directory is empty or lacks one, a stored or fetchable profile counts. */
    private Set<String> known(List<String> symbols) {
        Set<String> out = new HashSet<>();
        if (symbols.isEmpty()) return out;
        String marks = String.join(",", Collections.nCopies(symbols.size(), "?"));
        db.sql("SELECT symbol FROM securities WHERE symbol IN (" + marks + ")").params(symbols.toArray()).query(String.class).list().forEach(out::add);
        for (String s : symbols) if (!out.contains(s) && reference.profile(s).isPresent()) out.add(s);
        return out;
    }

    private Optional<Double> closeOn(String symbol, LocalDate date) {
        return prices.daily(symbol, date.minusDays(7), date.plusDays(1)).map(s -> s.value()).flatMap(list -> list.stream()
                .filter(c -> !c.date().isAfter(date)).reduce((a, b) -> b).map(PriceData.Close::value));
    }

    private long insert(long accountId, String symbol, String side, int quantity, double price, LocalDate date, String externalId) {
        BigDecimal unit = BigDecimal.valueOf(price).setScale(4, RoundingMode.HALF_UP);
        return Sql.insert(db, "INSERT INTO transactions(account_id, symbol, transaction_type, quantity, unit_price, total_amount, transaction_date, external_id) VALUES (?,?,?,?,?,?,?,?)",
                accountId, symbol, side, quantity, unit, unit.multiply(BigDecimal.valueOf(quantity)), at(date), externalId);
    }

    private static OffsetDateTime at(LocalDate d) { return d.atTime(15, 30).atOffset(ZoneOffset.UTC); }
}
