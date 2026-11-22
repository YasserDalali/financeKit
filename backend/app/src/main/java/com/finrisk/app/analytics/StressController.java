package com.finrisk.app.analytics;

import com.finrisk.api.model.*;
import com.finrisk.api.web.StressApi;
import com.finrisk.app.analytics.Analytics.Pos;
import com.finrisk.app.lens.Lens;
import com.finrisk.app.web.ApiException;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.PriceData.Close;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.*;

/** Stress tests: replay a historical window, or apply factor shocks. */
@RestController
public class StressController implements StressApi {
    record Scenario(String id, String name, ScenarioKind kind, LocalDate start, LocalDate end, String description, double[] shocks) {}

    /** Windows inside the stored ten-year price history; shocks are {market, rates, oil, inflation}. */
    static final List<Scenario> SCENARIOS = List.of(
            new Scenario("COVID_2020", "COVID crash", ScenarioKind.HISTORICAL, LocalDate.of(2020, 2, 19), LocalDate.of(2020, 3, 23), "S&P 500 peak to trough, February to March 2020.", null),
            new Scenario("BEAR_2022", "2022 rate-hike bear market", ScenarioKind.HISTORICAL, LocalDate.of(2022, 1, 3), LocalDate.of(2022, 10, 12), "Stocks and bonds fell together as rates rose.", null),
            new Scenario("Q4_2018", "Q4 2018 sell-off", ScenarioKind.HISTORICAL, LocalDate.of(2018, 9, 20), LocalDate.of(2018, 12, 24), "Fed tightening and trade-war fears.", null),
            new Scenario("MARKET_DOWN_20", "Market falls 20 %", ScenarioKind.FACTOR_SHOCK, null, null, "Broad market down 20 %, scaled by each holding's beta.", new double[]{-0.20, 0, 0, 0}),
            new Scenario("RATES_UP_200BP", "Rates up 2 points", ScenarioKind.FACTOR_SHOCK, null, null, "Ten-year yield up 2 percentage points.", new double[]{-0.05, 0.02, 0, 0}),
            new Scenario("OIL_SPIKE", "Oil up 60 %", ScenarioKind.FACTOR_SHOCK, null, null, "Oil price up 60 % with a mild market drop.", new double[]{-0.05, 0, 0.60, 0.01}));

    /**
     * Per-sector sensitivities to {rates, oil, inflation}. ponytail: rule-of-thumb illustration, not estimated;
     * replace with regressions on T10Y and WTI changes when those series are stored with keys.
     */
    private static final Map<String, double[]> SENSITIVITY = Map.of("REAL_ESTATE", new double[]{-6, 0, -1}, "UTILITIES", new double[]{-5, 0, -1},
            "FINANCIALS", new double[]{2, 0, 0}, "ENERGY", new double[]{-1, 0.4, 1}, "INFORMATION_TECHNOLOGY", new double[]{-4, -0.05, -2},
            "CONSUMER_DISCRETIONARY", new double[]{-3, -0.1, -2}, "BOND", new double[]{-6, 0, -3});
    private static final double[] DEFAULT_SENSITIVITY = {-2, -0.03, -1};

    private final RiskController risk;
    private final Analytics analytics;
    private final PriceData prices;

    public StressController(RiskController risk, Analytics analytics, PriceData prices) {
        this.risk = risk;
        this.analytics = analytics;
        this.prices = prices;
    }

    @Override
    public ResponseEntity<List<ScenarioResponse>> listStressScenarios() {
        return ResponseEntity.ok(SCENARIOS.stream().map(s -> new ScenarioResponse().id(s.id()).name(s.name()).kind(s.kind()).start(s.start()).end(s.end())
                .description(s.description())).toList());
    }

    @Override
    public ResponseEntity<StressResultResponse> runStress(Long accountId, StressRequest req) {
        List<Pos> pos = risk.positions(accountId);
        Scenario sc = req.getScenarioId() == null ? null : SCENARIOS.stream().filter(s -> s.id().equals(req.getScenarioId())).findFirst()
                .orElseThrow(() -> ApiException.notFound("Scenario"));
        double[] shocks = sc != null ? sc.shocks() : req.getShocks() == null ? null : new double[]{nz(req.getShocks().getMarket()), nz(req.getShocks().getRates()),
                nz(req.getShocks().getOil()), nz(req.getShocks().getInflation())};
        if (sc == null && shocks == null) throw ApiException.invalid("Give a scenarioId or shocks");
        var c = analytics.load(pos, RiskController.LOOKBACK_DAYS);
        var r = c.returns();
        Double benchWindow = sc != null && sc.kind() == ScenarioKind.HISTORICAL ? window(Analytics.BENCHMARK, sc, c.notices()) : null;
        List<HoldingStress> rows = new ArrayList<>();
        double pnl = 0;
        for (Pos p : pos) {
            int k = r.symbols().indexOf(p.symbol());
            double beta = k < 0 ? 1 : RiskMath.beta(r.series().get(k), r.benchmark());
            double ret;
            StressMethod method;
            if (sc != null && sc.kind() == ScenarioKind.HISTORICAL) {
                Double own = window(p.symbol(), sc, null);
                if (own != null) { ret = own; method = StressMethod.OWN_HISTORY; }
                else { ret = beta * (benchWindow == null ? 0 : benchWindow); method = StressMethod.BETA_PROXY; }
            } else {
                String sector = "BOND".equals(p.type()) ? "BOND" : analytics.profile(p.symbol()).map(x -> x.value().sector()).orElse("UNKNOWN");
                double[] s = SENSITIVITY.getOrDefault(sector, DEFAULT_SENSITIVITY);
                ret = beta * shocks[0] + s[0] * shocks[1] + s[1] * shocks[2] + s[2] * shocks[3];
                method = StressMethod.FACTOR_MODEL;
            }
            ret = Math.max(-1, ret);
            pnl += ret * p.value();
            rows.add(new HoldingStress().symbol(p.symbol()).weight(c.weight(p)).estimatedReturn(ret).method(method));
        }
        return ResponseEntity.ok(new StressResultResponse().accountId(accountId).scenarioId(sc == null ? null : sc.id()).portfolioPnl(pnl)
                .portfolioReturn(c.total() == 0 ? 0 : pnl / c.total()).holdings(rows).dataNotices(c.notices()));
    }

    /** Close-to-close return over the window, or null when the symbol has no prices covering it. */
    private Double window(String symbol, Scenario sc, List<DataNotice> notices) {
        var d = prices.daily(symbol, sc.start().minusDays(7), sc.end());
        if (d.isEmpty()) { if (notices != null) notices.add(Lens.notice(symbol, "prices", d)); return null; }
        List<Close> v = d.get().value();
        if (v.isEmpty() || v.get(0).date().isAfter(sc.start().plusDays(5))) return null;
        Close first = v.stream().filter(x -> !x.date().isAfter(sc.start())).reduce((a, b) -> b).orElse(v.get(0));
        return v.get(v.size() - 1).value() / first.value() - 1;
    }

    private static double nz(Double d) { return d == null ? 0 : d; }
}
