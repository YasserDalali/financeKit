package com.finrisk.app.analytics;

import com.finrisk.api.model.*;
import com.finrisk.api.web.XRayApi;
import com.finrisk.app.analytics.Analytics.Context;
import com.finrisk.app.analytics.Analytics.Pos;
import com.finrisk.app.portfolio.Ledger;
import com.finrisk.app.web.ApiException;
import com.finrisk.marketdata.SymbolPolicy;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

import static com.finrisk.app.analytics.RiskMath.*;

/** Portfolio X-Ray for any list of positions, and account costs. No expense-ratio or yield source exists yet: those stay null. */
@RestController
public class XRayController implements XRayApi {
    private final Analytics analytics;
    private final RiskController risk;
    private final Ledger ledger;
    private final JdbcClient db;

    public XRayController(Analytics analytics, RiskController risk, Ledger ledger, JdbcClient db) {
        this.analytics = analytics;
        this.risk = risk;
        this.ledger = ledger;
        this.db = db;
    }

    @Override
    public ResponseEntity<PortfolioAnalysisResponse> analyzePortfolio(PortfolioAnalysisRequest req) {
        List<Pos> pos = new ArrayList<>();
        for (PositionInput p : req.getPositions()) {
            if (!SymbolPolicy.isValid(p.getSymbol()) || p.getValue() == null || p.getValue() <= 0) throw ApiException.invalid("Each position needs a symbol and a positive value");
            String s = SymbolPolicy.normalize(p.getSymbol());
            String type = analytics.profile(s).map(x -> x.value().type()).orElse("STOCK");
            pos.add(new Pos(s, s, type, p.getValue()));
        }
        Context c = analytics.load(pos, RiskController.LOOKBACK_DAYS);
        var lt = analytics.lookThrough(c);
        var r = c.returns();
        Map<String, Double> sectors = new TreeMap<>();
        for (Analytics.Exposure e : lt.exposures().values())
            sectors.merge(analytics.profile(e.symbol()).map(x -> x.value().sector()).orElse("UNKNOWN"), e.effective(), Double::sum);
        double identified = lt.exposures().values().stream().mapToDouble(Analytics.Exposure::effective).sum();
        var geo = risk.geography(c, lt);
        return ResponseEntity.ok(new PortfolioAnalysisResponse().totalValue(c.total()).identifiedCoverage(identified)
                .exposures(RiskController.exposures(lt)).overlaps(RiskController.pairs(lt))
                .sectors(sectors.entrySet().stream().map(e -> new SectorWeight().sector(e.getKey()).weight(e.getValue())).toList())
                .countries(geo.getCountries()).riskContributors(RiskController.contributions(r))
                .volatility(r.usable() ? annualVol(r.portfolio()) : null).beta(r.usable() ? beta(r.portfolio(), r.benchmark()) : null)
                .maxDrawdown(r.usable() ? min(drawdowns(r.portfolio())) : null).benchmark(Analytics.BENCHMARK)
                .costs(costs(pos, Map.of(), req.getTaxRate())).dataNotices(c.notices()));
    }

    @Override
    public ResponseEntity<CostsResponse> getCosts(Long accountId, Double taxRate) {
        ledger.owned(accountId);
        List<Pos> pos = risk.positions(accountId);
        Map<String, Double> expense = new HashMap<>();
        db.sql("SELECT symbol, expense_ratio FROM assets WHERE expense_ratio IS NOT NULL").query((rs, i) -> expense.put(rs.getString(1), rs.getDouble(2))).list();
        return ResponseEntity.ok(new CostsResponse().accountId(accountId).totalValue(pos.stream().mapToDouble(Pos::value).sum())
                .costs(costs(pos, expense, taxRate)).dataNotices(List.of()));
    }

    /** Expense ratios come only from what was entered on the asset; yields have no source yet, so income and tax drag stay null. */
    static CostSummary costs(List<Pos> pos, Map<String, Double> expense, double taxRate) {
        List<PositionCost> rows = pos.stream().map(p -> {
            Double er = expense.get(p.symbol());
            return new PositionCost().symbol(p.symbol()).value(p.value()).expenseRatio(er).annualCost(er == null ? null : er * p.value());
        }).toList();
        double covered = rows.stream().filter(x -> x.getExpenseRatio() != null).mapToDouble(PositionCost::getValue).sum();
        Double cost = covered == 0 ? null : rows.stream().filter(x -> x.getAnnualCost() != null).mapToDouble(PositionCost::getAnnualCost).sum();
        return new CostSummary().positions(rows).taxRate(taxRate).annualCost(cost).weightedExpenseRatio(cost == null ? null : cost / covered);
    }
}
