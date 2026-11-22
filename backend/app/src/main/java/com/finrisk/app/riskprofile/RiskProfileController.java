package com.finrisk.app.riskprofile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.api.model.*;
import com.finrisk.api.web.RiskProfileApi;
import com.finrisk.app.analytics.Analytics;
import com.finrisk.app.analytics.Analytics.Context;
import com.finrisk.app.analytics.Analytics.Pos;
import com.finrisk.app.analytics.RiskMath;
import com.finrisk.app.portfolio.Ledger;
import com.finrisk.app.web.ApiException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

/** The per-account risk-tolerance wizard and the fit card. Design and scoring: docs/risk-profile.md. */
@RestController
public class RiskProfileController implements RiskProfileApi {
    static final int VERSION = 1;

    record Q(String id, String part, String text, String note, String[][] options) {} // option = {id, label, points}

    static final List<Q> QUESTIONS = List.of(
            new Q("A1", "A", "When will you first need to take money out of this account?", null, opts("under 2 years", "2 to 5 years", "5 to 10 years", "10 to 20 years", "over 20 years")),
            new Q("A2", "A", "How would you cover a sudden expense of 3 months of living costs?", null, opts("I would have to sell investments", "I would borrow",
                    "Savings would cover part of it", "Savings would cover it fully", "Savings would cover it and leave a cushion")),
            new Q("A3", "A", "How stable is your income over the next 5 years?", null, opts("I may lose it soon", "It varies a lot", "Mostly stable", "Stable", "Stable and likely to grow")),
            new Q("A4", "A", "What share of everything you own does this account hold?", null, opts("over 75 %", "50 to 75 %", "25 to 50 %", "10 to 25 %", "under 10 %")),
            new Q("A5", "A", "How many people depend on this money or your income?", null, opts("Several, and this money matters to them", "One or two",
                    "One, partly", "None, but I have commitments", "None")),
            new Q("A6", "A", "Will you withdraw regularly from this account?", null, opts("Most of it soon", "A large part each year", "A small part each year", "Only rarely", "Never, it only grows")),
            new Q("B1", "B", "The account is worth 10,000. At which loss would you sell everything?", null, opts("at a 5 % loss", "at 10 %", "at 20 %", "at 30 %", "I would hold even at 40 % or more")),
            new Q("B2", "B", "Think of the last big market fall you lived through. What did you do?", "If you have never invested, choose \"never invested\".",
                    new String[][]{{"0", "Sold everything", "0"}, {"1", "Sold some", "1"}, {"2", "Did nothing but felt sick", "2"}, {"3", "Did nothing and stayed calm", "3"},
                            {"4", "Bought more", "4"}, {"never", "Never invested", "1"}}),
            new Q("B3", "B", "Choose one: a sure gain of 5 %, or an even chance of +20 % or -5 %?", null, bet()),
            new Q("B4", "B", "Choose one: a sure gain of 5 %, or an even chance of +35 % or -15 %?", null, bet()),
            new Q("B5", "B", "Choose one: a sure gain of 5 %, or an even chance of +60 % or -30 %?", null, bet()),
            new Q("B6", "B", "Your portfolio drops 15 % in one month with no news. How do you feel?", null, opts("I panic", "I worry a lot", "I worry a little", "I accept it as normal", "I see a chance to buy")),
            new Q("B7", "B", "How often do you check your balance when markets are falling?", null, opts("Many times a day", "Daily", "Weekly", "Monthly", "Rarely")),
            new Q("C1", "C", "What matters most for this account?", null, opts("Keep what I have", "Income with little loss", "Balanced", "Growth with some losses", "Highest growth, large swings are fine")),
            new Q("C2", "C", "Compared with people you know, how much risk do you take with money?", null, opts("Much less", "Less", "The same", "More", "Much more")));

    /** Band limits: max drawdown, target volatility, average correlation, ETF overlap, largest holding, top 3 weight. */
    static final Map<RiskBand, double[]> LIMITS = new EnumMap<>(Map.of(
            RiskBand.VERY_LOW, new double[]{0.08, 0.05, 0.60, 0.40, 0.10, 0.25}, RiskBand.LOW, new double[]{0.14, 0.08, 0.60, 0.40, 0.15, 0.35},
            RiskBand.MODERATE, new double[]{0.22, 0.12, 0.70, 0.50, 0.20, 0.45}, RiskBand.MODERATE_HIGH, new double[]{0.32, 0.16, 0.80, 0.60, 0.25, 0.55},
            RiskBand.HIGH, new double[]{0.45, 0.21, 0.85, 0.70, 0.35, 0.70}));

    private static String[][] opts(String... labels) {
        String[][] o = new String[labels.length][];
        for (int i = 0; i < labels.length; i++) o[i] = new String[]{String.valueOf(i), labels[i], String.valueOf(i)};
        return o;
    }

    private static String[][] bet() { return new String[][]{{"sure", "The sure 5 %", "0"}, {"bet", "The even chance", "4"}}; }

    private final JdbcClient db;
    private final Ledger ledger;
    private final Analytics analytics;
    private final com.finrisk.app.analytics.RiskController risk;
    private final ObjectMapper json;

    public RiskProfileController(JdbcClient db, Ledger ledger, Analytics analytics, com.finrisk.app.analytics.RiskController risk, ObjectMapper json) {
        this.db = db;
        this.ledger = ledger;
        this.analytics = analytics;
        this.risk = risk;
        this.json = json;
    }

    @Override
    public ResponseEntity<Questionnaire> getRiskQuestionnaire() {
        return ResponseEntity.ok(new Questionnaire().version(VERSION).estimatedMinutes(4)
                .disclaimer("A planning aid, not investment advice or a suitability test.")
                .parts(List.of(part("A", "What this account can afford", "CAPACITY"), part("B", "What you can stomach", "WILLINGNESS"),
                        part("C", "What you want from the account", "WILLINGNESS")))
                .questions(QUESTIONS.stream().map(q -> new Question().id(q.id()).part(Question.PartEnum.fromValue(q.part())).text(q.text()).note(q.note())
                        .options(Arrays.stream(q.options()).map(o -> new QuestionOption().id(o[0]).label(o[1]).points(Double.parseDouble(o[2]))).toList())).toList()));
    }

    private static QuestionnairePart part(String id, String title, String scores) {
        return new QuestionnairePart().id(QuestionnairePart.IdEnum.fromValue(id)).title(title).scores(QuestionnairePart.ScoresEnum.fromValue(scores));
    }

    @Override
    public ResponseEntity<RiskProfile> getRiskProfile(Long accountId) {
        ledger.owned(accountId);
        return ResponseEntity.ok(load(accountId).orElseThrow(() -> ApiException.notFound("Risk profile")));
    }

    @Override
    @Transactional
    public ResponseEntity<RiskProfile> saveRiskProfile(Long accountId, RiskProfileRequest req) {
        ledger.owned(accountId);
        if (!Objects.equals(req.getQuestionnaireVersion(), VERSION)) throw ApiException.invalid("Unknown questionnaire version");
        RiskProfile p = score(accountId, req.getAnswers(), OffsetDateTime.now(ZoneOffset.UTC));
        try {
            String payload = json.writeValueAsString(p);
            if (db.sql("UPDATE risk_profiles SET payload = ?, completed_at = ? WHERE account_id = ?").params(payload, p.getCompletedAt(), accountId).update() == 0)
                db.sql("INSERT INTO risk_profiles(account_id, payload, completed_at) VALUES (?,?,?)").params(accountId, payload, p.getCompletedAt()).update();
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        return ResponseEntity.ok(p);
    }

    private Optional<RiskProfile> load(long accountId) {
        return db.sql("SELECT payload FROM risk_profiles WHERE account_id = ?").param(accountId).query(String.class).optional().map(s -> {
            try { return json.readValue(s, RiskProfile.class); } catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException(e); }
        });
    }

    /** Scoring exactly as docs/risk-profile.md: capacity, willingness, lower one governs. */
    static RiskProfile score(long accountId, Map<String, String> answers, OffsetDateTime now) {
        Map<String, Double> pts = new HashMap<>();
        for (Q q : QUESTIONS) {
            String a = answers.get(q.id());
            String[] opt = a == null ? null : Arrays.stream(q.options()).filter(o -> o[0].equals(a)).findFirst().orElse(null);
            if (opt == null) throw ApiException.invalid("Missing or unknown answer for " + q.id());
            pts.put(q.id(), Double.parseDouble(opt[2]));
        }
        List<RiskProfileFlag> flags = new ArrayList<>();
        double b1 = pts.get("B1");
        if (b1 == 4 && "0".equals(answers.get("B2"))) { flags.add(RiskProfileFlag.B1_B2_CONFLICT); b1 = 0; } // behaviour beats the stated answer
        if ("never".equals(answers.get("B2"))) flags.add(RiskProfileFlag.NEVER_INVESTED);
        boolean[] ladder = {"bet".equals(answers.get("B3")), "bet".equals(answers.get("B4")), "bet".equals(answers.get("B5"))};
        int bets = (ladder[0] ? 1 : 0) + (ladder[1] ? 1 : 0) + (ladder[2] ? 1 : 0);
        if ((!ladder[0] && (ladder[1] || ladder[2])) || (!ladder[1] && ladder[2])) flags.add(RiskProfileFlag.LADDER_GAP);
        double ladderPoints = new double[]{0, 1, 3, 4}[bets];

        double capacity = avg(pts, "A1", "A2", "A3", "A4", "A5", "A6") / 4 * 100;
        if (pts.get("A1") == 0 || pts.get("A2") == 0) capacity = Math.min(capacity, 40);
        double behaviour = (b1 + pts.get("B2") + pts.get("B6") + pts.get("B7")) / 4;
        double willingness = (behaviour * 0.5 + ladderPoints * 0.3 + avg(pts, "C1", "C2") * 0.2) / 4 * 100;
        if (Math.abs(capacity - willingness) > 30) flags.add(RiskProfileFlag.SCORE_GAP);
        Map<String, Long> same = new HashMap<>();
        QUESTIONS.stream().filter(q -> q.options().length >= 5).forEach(q -> same.merge(answers.get(q.id()), 1L, Long::sum));
        long fiveOption = QUESTIONS.stream().filter(q -> q.options().length >= 5).count();
        if (same.values().stream().max(Long::compare).orElse(0L) >= fiveOption * 0.8) flags.add(RiskProfileFlag.SAME_ANSWERS);

        double tolerance = Math.min(capacity, willingness);
        RiskBand band = tolerance <= 20 ? RiskBand.VERY_LOW : tolerance <= 40 ? RiskBand.LOW : tolerance <= 60 ? RiskBand.MODERATE
                : tolerance <= 80 ? RiskBand.MODERATE_HIGH : RiskBand.HIGH;
        return new RiskProfile().accountId(accountId).questionnaireVersion(VERSION).answers(new LinkedHashMap<>(answers)).capacityScore(round(capacity))
                .willingnessScore(round(willingness)).toleranceScore(round(tolerance))
                .limitedBy(capacity <= willingness ? RiskProfile.LimitedByEnum.CAPACITY : RiskProfile.LimitedByEnum.WILLINGNESS)
                .band(band).maxDrawdown(LIMITS.get(band)[0]).targetVolatility(LIMITS.get(band)[1]).flags(flags).completedAt(now).reviewDueAt(now.plusMonths(12));
    }

    private static double avg(Map<String, Double> p, String... ids) { return Arrays.stream(ids).mapToDouble(p::get).average().orElse(0); }

    private static double round(double v) { return Math.round(v * 10) / 10.0; }

    @Override
    public ResponseEntity<RiskFit> getRiskFit(Long accountId) {
        ledger.owned(accountId);
        RiskProfile p = load(accountId).orElseThrow(() -> ApiException.notFound("Risk profile"));
        double[] lim = LIMITS.get(p.getBand());
        Context c = analytics.load(risk_positions(accountId), 400);
        var r = c.returns();
        Double vol = r.usable() ? RiskMath.annualVol(r.portfolio()) : null;
        double[] dd = r.usable() ? RiskMath.drawdowns(r.portfolio()) : null;
        Double mcLoss = null;
        if (r.usable() && c.total() > 0) {
            MonteCarloResponse mc = com.finrisk.app.analytics.RiskControllerAccess.monteCarlo(r.portfolio(), c.total(), 252, 2000);
            mcLoss = mc.getVar95() / c.total();
        }
        var lt = analytics.lookThrough(c);
        List<OverlapPair> pairs = com.finrisk.app.analytics.RiskControllerAccess.pairs(lt);
        List<Double> weights = c.positions().stream().map(c::weight).sorted(Comparator.reverseOrder()).toList();
        List<RiskFitRow> rows = new ArrayList<>(List.of(
                row(RiskFitRow.MetricEnum.VOLATILITY, "Annual volatility", vol, lim[1], vol == null ? "Not enough price history" : null),
                row(RiskFitRow.MetricEnum.MAX_DRAWDOWN, "Largest fall in the last year", dd == null ? null : -RiskMath.min(dd), lim[0], dd == null ? "Not enough price history" : null),
                row(RiskFitRow.MetricEnum.CURRENT_DRAWDOWN, "Current fall from the peak", dd == null ? null : -dd[dd.length - 1], lim[0], dd == null ? "Not enough price history" : null),
                row(RiskFitRow.MetricEnum.MONTE_CARLO_LOSS_95, "One-year loss in a bad year (95 %)", mcLoss, lim[0], mcLoss == null ? "Not enough price history" : null),
                row(RiskFitRow.MetricEnum.AVG_CORRELATION, "How much holdings move together", com.finrisk.app.analytics.RiskControllerAccess.avgCorrelation(r), lim[2],
                        r.symbols().size() < 2 ? "Fewer than two holdings with prices" : null)));
        Double maxOverlap = pairs.stream().map(OverlapPair::getOverlap).max(Double::compare).orElse(null);
        RiskFitRow overlap = row(RiskFitRow.MetricEnum.MAX_ETF_OVERLAP, "Largest overlap between two funds", maxOverlap, lim[3], null);
        if (lt.funds().size() < 2) overlap.status(RiskFitRow.StatusEnum.WITHIN).note("Fewer than two funds");
        rows.add(overlap);
        rows.add(row(RiskFitRow.MetricEnum.LARGEST_HOLDING, "Largest single holding", weights.isEmpty() ? null : weights.get(0), lim[4], weights.isEmpty() ? "No holdings" : null));
        rows.add(row(RiskFitRow.MetricEnum.TOP3_WEIGHT, "Top three holdings together", weights.isEmpty() ? null : weights.stream().limit(3).mapToDouble(Double::doubleValue).sum(),
                lim[5], weights.isEmpty() ? "No holdings" : null));
        return ResponseEntity.ok(new RiskFit().accountId(accountId).band(p.getBand()).toleranceScore(p.getToleranceScore())
                .limitedBy(RiskFit.LimitedByEnum.fromValue(p.getLimitedBy().getValue())).rows(rows).dataNotices(c.notices()));
    }

    private List<Pos> risk_positions(long accountId) {
        return ledger.positions(accountId).stream().map(x -> new Pos(x.symbol(), x.name(), x.assetType(), x.marketValue())).toList();
    }

    /** "Near" means above 90 % of the limit and up to the limit. */
    static RiskFitRow row(RiskFitRow.MetricEnum metric, String label, Double value, double limit, String note) {
        RiskFitRow.StatusEnum status = value == null ? RiskFitRow.StatusEnum.UNKNOWN : value > limit ? RiskFitRow.StatusEnum.ABOVE
                : value > 0.9 * limit ? RiskFitRow.StatusEnum.NEAR : RiskFitRow.StatusEnum.WITHIN;
        return new RiskFitRow().metric(metric).label(label).value(value).limit(limit).status(status).note(note);
    }
}
