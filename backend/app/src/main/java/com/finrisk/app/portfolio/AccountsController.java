package com.finrisk.app.portfolio;

import com.finrisk.api.model.AccountCreateRequest;
import com.finrisk.api.model.AccountResponse;
import com.finrisk.api.model.Currency;
import com.finrisk.api.model.PageOfAccounts;
import com.finrisk.api.model.PageOfTransactions;
import com.finrisk.api.model.TransactionResponse;
import com.finrisk.api.model.TransactionType;
import com.finrisk.api.web.AccountsApi;
import com.finrisk.api.web.TransactionsApi;
import com.finrisk.app.security.CurrentUser;
import com.finrisk.app.web.ApiException;
import com.finrisk.app.web.Paging;
import com.finrisk.marketdata.SymbolPolicy;
import com.finrisk.app.web.Sql;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
public class AccountsController implements AccountsApi, TransactionsApi {
    private static final String ACCOUNT_COLS = "id, user_id, account_name, cash_balance, currency, created_at";

    private final JdbcClient db;
    private final Ledger ledger;
    private final SamplePortfolio sample;

    public AccountsController(JdbcClient db, Ledger ledger, SamplePortfolio sample) {
        this.db = db;
        this.ledger = ledger;
        this.sample = sample;
    }

    @Override
    @Transactional
    public ResponseEntity<AccountResponse> createSampleAccount() {
        return ResponseEntity.status(HttpStatus.CREATED).body(dto(ledger.owned(sample.create(CurrentUser.id()))));
    }

    @Override
    public ResponseEntity<PageOfAccounts> listAccounts(Integer page, Integer size, List<String> sort) {
        Paging p = new Paging(page, size);
        String order = Paging.orderBy(sort, Map.of("accountName", "account_name", "createdAt", "created_at", "cashBalance", "cash_balance"), "id");
        long total = db.sql("SELECT COUNT(*) FROM accounts WHERE user_id = ?").param(CurrentUser.id()).query(Long.class).single();
        List<AccountResponse> content = db.sql("SELECT " + ACCOUNT_COLS + " FROM accounts WHERE user_id = ?" + order + " LIMIT ? OFFSET ?")
                .params(CurrentUser.id(), p.size(), p.offset()).query(Ledger.Account.class).list().stream().map(AccountsController::dto).toList();
        return ResponseEntity.ok(new PageOfAccounts().content(content).page(p.page()).size(p.size()).totalElements(total)
                .totalPages(p.totalPages(total)).first(p.page() == 0).last(p.last(total)));
    }

    @Override
    @Transactional
    public ResponseEntity<AccountResponse> createAccount(AccountCreateRequest req) {
        double deposit = req.getInitialDeposit() == null ? 0 : req.getInitialDeposit();
        if (deposit < 0) throw ApiException.invalid("initialDeposit must not be negative");
        long id = Sql.insert(db, "INSERT INTO accounts(user_id, account_name, cash_balance) VALUES (?,?,?)",
                CurrentUser.id(), req.getAccountName().trim(), BigDecimal.valueOf(deposit));
        return ResponseEntity.status(HttpStatus.CREATED).body(dto(ledger.owned(id)));
    }

    @Override
    public ResponseEntity<AccountResponse> getAccount(Long id) {
        return ResponseEntity.ok(dto(ledger.owned(id)));
    }

    @Override
    public ResponseEntity<PageOfTransactions> listAccountTransactions(Long accountId, Integer page, Integer size, List<String> sort,
                                                                       TransactionType type, String symbol, OffsetDateTime from, OffsetDateTime to) {
        ledger.owned(accountId);
        Paging p = new Paging(page, size);
        StringBuilder where = new StringBuilder(" WHERE t.account_id = ?");
        List<Object> args = new ArrayList<>(List.of(accountId));
        if (type != null) { where.append(" AND t.transaction_type = ?"); args.add(type.getValue()); }
        if (symbol != null && !symbol.isBlank()) { where.append(" AND t.symbol = ?"); args.add(SymbolPolicy.normalize(symbol)); }
        if (from != null) { where.append(" AND t.transaction_date >= ?"); args.add(from); }
        if (to != null) { where.append(" AND t.transaction_date <= ?"); args.add(to); }
        long total = db.sql("SELECT COUNT(*) FROM transactions t" + where).params(args).query(Long.class).single();
        String order = Paging.orderBy(sort, Map.of("transactionDate", "t.transaction_date", "totalAmount", "t.total_amount", "quantity", "t.quantity"), "t.transaction_date DESC, t.id DESC");
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(p.size());
        pageArgs.add(p.offset());
        List<TransactionResponse> content = db.sql("SELECT t.* FROM transactions t" + where + order + " LIMIT ? OFFSET ?")
                .params(pageArgs).query((rs, i) -> new TransactionResponse().id(rs.getLong("id")).accountId(rs.getLong("account_id"))
                        .symbol(rs.getString("symbol"))
                        .transactionType(TransactionType.fromValue(rs.getString("transaction_type"))).quantity(rs.getInt("quantity"))
                        .unitPrice(rs.getDouble("unit_price")).totalAmount(rs.getDouble("total_amount")).currency(Currency.USD)
                        .transactionDate(rs.getObject("transaction_date", OffsetDateTime.class))).list();
        return ResponseEntity.ok(new PageOfTransactions().content(content).page(p.page()).size(p.size()).totalElements(total)
                .totalPages(p.totalPages(total)).first(p.page() == 0).last(p.last(total)));
    }

    static AccountResponse dto(Ledger.Account a) {
        return new AccountResponse().id(a.id()).userId(a.userId()).accountName(a.accountName())
                .cashBalance(a.cashBalance().doubleValue()).currency(Currency.fromValue(a.currency())).createdAt(a.createdAt());
    }
}
