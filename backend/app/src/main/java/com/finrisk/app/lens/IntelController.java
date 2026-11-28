package com.finrisk.app.lens;

import com.finrisk.api.model.*;
import com.finrisk.api.web.IntelApi;
import com.finrisk.app.portfolio.Ledger;
import com.finrisk.marketdata.SignalsData;
import com.finrisk.marketdata.SignalsData.InsiderTrade;
import com.finrisk.marketdata.SignalsData.Trend;
import com.finrisk.marketdata.Sourced;
import com.finrisk.marketdata.SymbolPolicy;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.*;

import static com.finrisk.app.lens.Lens.*;

/** Market intelligence per symbol, and a per-holding summary for an account. */
@RestController
public class IntelController implements IntelApi {
    private final SignalsData signals;
    private final Ledger ledger;

    public IntelController(SignalsData signals, Ledger ledger) {
        this.signals = signals;
        this.ledger = ledger;
    }

    @Override
    public ResponseEntity<InsidersResponse> getInsiders(String symbol, LocalDate since) {
        var s = need(signals.insiders(symbol), "insider trades for " + symbol);
        LocalDate from = since == null ? LocalDate.now().minusYears(1) : since;
        return ResponseEntity.ok(new InsidersResponse().symbol(SymbolPolicy.normalize(symbol)).freshness(fresh(s)).netShares90d(net90(s.value()))
                .trades(s.value().stream().filter(t -> !t.date().isBefore(from)).map(t -> new InsiderTradeDto().insider(t.insider()).date(t.date())
                        .code(t.code()).shares(t.shares()).acquired(t.acquired()).price(t.price()).sharesAfter(t.sharesAfter()).role(t.role())).toList()));
    }

    /** Open-market purchases (P) minus sales (S) over 90 days; grants and option exercises are not conviction signals. */
    static double net90(List<InsiderTrade> trades) {
        LocalDate from = LocalDate.now().minusDays(90);
        return trades.stream().filter(t -> !t.date().isBefore(from))
                .mapToDouble(t -> "P".equals(t.code()) ? t.shares() : "S".equals(t.code()) ? -t.shares() : 0).sum();
    }

    @Override
    public ResponseEntity<InstitutionalResponse> getInstitutional(String symbol) {
        var s = need(signals.institutional(symbol), "institutional holders for " + symbol);
        return ResponseEntity.ok(new InstitutionalResponse().symbol(SymbolPolicy.normalize(symbol)).freshness(fresh(s))
                .holders(s.value().stream().map(h -> new HolderDto().holder(h.holder()).shares(h.shares()).reportDate(h.reportDate()).valueUsd(h.valueUsd())).toList()));
    }

    @Override
    public ResponseEntity<FilingsResponse> getFilings(String symbol, List<String> forms, Integer limit) {
        var s = need(signals.filings(symbol), "filings for " + symbol);
        Set<String> wanted = forms == null || forms.isEmpty() ? null : new HashSet<>(forms);
        return ResponseEntity.ok(new FilingsResponse().symbol(SymbolPolicy.normalize(symbol)).freshness(fresh(s))
                .filings(s.value().stream().filter(f -> wanted == null || wanted.contains(f.form())).limit(limit)
                        .map(f -> new FilingDto().form(f.form()).filed(f.filed()).accession(f.accession()).url(f.url()).periodOfReport(f.periodOfReport())).toList()));
    }

    @Override
    public ResponseEntity<RecommendationsResponse> getRecommendations(String symbol) {
        var s = need(signals.recommendations(symbol), "recommendations for " + symbol);
        return ResponseEntity.ok(new RecommendationsResponse().symbol(SymbolPolicy.normalize(symbol)).freshness(fresh(s))
                .trends(s.value().stream().map(IntelController::trend).toList()));
    }

    @Override
    public ResponseEntity<NextEarningsResponse> getNextEarnings(String symbol) {
        var s = need(signals.nextEarnings(symbol), "an earnings date for " + symbol);
        return ResponseEntity.ok(new NextEarningsResponse().symbol(SymbolPolicy.normalize(symbol)).date(s.value().date())
                .timing(s.value().timing() == null ? null : NextEarningsResponse.TimingEnum.fromValue(s.value().timing())).freshness(fresh(s)));
    }

    @Override
    public ResponseEntity<SignalsResponse> getAccountSignals(Long accountId) {
        ledger.owned(accountId);
        List<HoldingSignals> rows = new ArrayList<>();
        List<DataNotice> notices = new ArrayList<>();
        for (Ledger.Position p : ledger.positions(accountId)) {
            if (!"STOCK".equals(p.assetType())) continue;
            HoldingSignals h = new HoldingSignals().symbol(p.symbol());
            Optional<Sourced<List<InsiderTrade>>> ins = signals.insiders(p.symbol());
            ins.ifPresent(s -> h.insiderNetShares90d(net90(s.value())));
            Optional<Sourced<List<Trend>>> rec = signals.recommendations(p.symbol());
            rec.flatMap(s -> s.value().stream().max(Comparator.comparing(Trend::month))).ifPresent(t -> h.latestRating(trend(t)));
            Optional<Sourced<SignalsData.Earnings>> earn = signals.nextEarnings(p.symbol());
            earn.ifPresent(s -> h.nextEarnings(new HoldingSignalsNextEarnings().date(s.value().date())
                    .timing(s.value().timing() == null ? null : HoldingSignalsNextEarnings.TimingEnum.fromValue(s.value().timing()))));
            for (var e : Map.of("insiders", ins, "ratings", rec).entrySet())
                if (e.getValue().isEmpty() || e.getValue().get().stale()) notices.add(notice(p.symbol(), e.getKey(), e.getValue()));
            rows.add(h);
        }
        return ResponseEntity.ok(new SignalsResponse().accountId(accountId).holdings(rows).dataNotices(notices));
    }

    private static RecommendationTrendDto trend(Trend t) {
        return new RecommendationTrendDto().month(t.month()).strongBuy(t.strongBuy()).buy(t.buy()).hold(t.hold()).sell(t.sell()).strongSell(t.strongSell());
    }
}
