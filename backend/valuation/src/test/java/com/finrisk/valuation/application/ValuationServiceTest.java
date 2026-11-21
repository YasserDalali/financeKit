package com.finrisk.valuation.application;

import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.Peer;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.valuation.domain.GrowthStage;
import com.finrisk.valuation.domain.InsufficientPeerDataException;
import com.finrisk.valuation.domain.ValuationSignal;
import com.finrisk.valuation.domain.Verdict;
import com.finrisk.valuation.support.FakeMarketData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ValuationServiceTest {

    private final FakeMarketData data = new FakeMarketData();
    private final ValuationService service = new ValuationService(data);

    @BeforeEach
    void quoteForAapl() {
        data.quotes.put("AAPL", new Quote("AAPL", new BigDecimal("80"), new BigDecimal("10"), new BigDecimal("2.0")));
    }

    private static DcfCommand dcf(Double fcf, Double shares) {
        return new DcfCommand("AAPL", fcf, shares, 0.0, 2, null, 0.10, 0.0);
    }

    // ---- DCF

    @Test
    void dcfUsesTheFiguresInTheRequest() {
        DcfOutcome out = service.dcf(new DcfCommand(
                "AAPL", 100.0, 10.0, null, 2, List.of(new GrowthStage(2, 0.0)), 0.10, 0.0));

        assertThat(out.ticker()).isEqualTo("AAPL");
        assertThat(out.price()).isEqualTo(80.0);
        assertThat(out.result().intrinsicValue()).isCloseTo(100.0, within(1e-9));
        assertThat(out.result().upside()).isCloseTo(0.25, within(1e-9));
    }

    @Test
    void dcfFillsMissingFigureFromFundamentalsAndBuildsOneStageFromTheGrowthRate() {
        data.fundamentals.put("AAPL", new Fundamentals(new BigDecimal("100"), new BigDecimal("10"), null, null));

        DcfOutcome out = service.dcf(dcf(null, null));

        assertThat(out.result().intrinsicValue()).isCloseTo(100.0, within(1e-9));
    }

    @Test
    void dcfFallsBackToTheQuoteForSharesWhenFundamentalsLackThem() {
        data.fundamentals.put("AAPL", new Fundamentals(new BigDecimal("100"), null, null, null));

        assertThat(service.dcf(dcf(null, null)).result().intrinsicValue()).isCloseTo(100.0, within(1e-9));
    }

    @Test
    void dcfUsesTheQuoteForSharesWhenNoFundamentalsExistAtAll() {
        // fcf in the request, no shares in the request, no fundamentals: the quote's share count (10) is used
        assertThat(service.dcf(dcf(100.0, null)).result().intrinsicValue()).isCloseTo(100.0, within(1e-9));
    }

    @Test
    void dcfRejectsNonPositiveFreeCashFlow() {
        assertThatThrownBy(() -> service.dcf(dcf(-5.0, 10.0)))
                .isInstanceOf(ValuationNotApplicableException.class)
                .hasMessageContaining("positive");
    }

    @Test
    void dcfWithoutAnyCashFlowDataIsNotApplicable() {
        assertThatThrownBy(() -> service.dcf(dcf(null, null)))
                .isInstanceOf(ValuationNotApplicableException.class);
    }

    @Test
    void ratesAreCheckedBeforeAnyDataIsFetched() {
        FakeMarketData empty = new FakeMarketData(); // no quote: a fetch would give TickerNotFound
        assertThatThrownBy(() -> new ValuationService(empty).dcf(
                new DcfCommand("ZZZ", 100.0, 10.0, 0.0, 2, null, 0.02, 0.03)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("discountRate");
    }

    @Test
    void anUnknownTickerIsNotFound() {
        assertThatThrownBy(() -> service.dcf(new DcfCommand("ZZZ", 100.0, 10.0, 0.0, 2, null, 0.10, 0.0)))
                .isInstanceOf(TickerNotFoundException.class)
                .hasMessageContaining("ZZZ");
    }

    // ---- DDM

    @Test
    void ddmUsesTheQuoteDividendWhenNoneIsGiven() {
        DdmOutcome out = service.ddm(new DdmCommand("AAPL", null, 0.08, 0.03, null, null));

        assertThat(out.model()).isEqualTo("gordon");
        assertThat(out.dividendPerShare()).isEqualTo(2.0);
        assertThat(out.result().intrinsicValue()).isCloseTo(41.2, within(1e-9));
        assertThat(out.result().upside()).isCloseTo((41.2 - 80.0) / 80.0, within(1e-9));
    }

    @Test
    void ddmTwoStageWithAnExplicitDividend() {
        DdmOutcome out = service.ddm(new DdmCommand("AAPL", 1.0, 0.10, 0.02, 2, 0.10));

        assertThat(out.model()).isEqualTo("two-stage");
        assertThat(out.result().intrinsicValue()).isCloseTo(14.75, within(1e-9));
    }

    @Test
    void ddmDoesNotApplyToANonPayer() {
        data.quotes.put("NVDA", new Quote("NVDA", new BigDecimal("100"), null, BigDecimal.ZERO));

        assertThatThrownBy(() -> service.ddm(new DdmCommand("NVDA", null, 0.08, 0.03, null, null)))
                .isInstanceOf(ValuationNotApplicableException.class)
                .hasMessageContaining("NVDA");
    }

    // ---- Lynch

    @Test
    void lynchPullsEpsAndGrowthFromFundamentals() {
        data.fundamentals.put("AAPL", new Fundamentals(null, null, new BigDecimal("5.0"), new BigDecimal("0.20")));
        data.quotes.put("AAPL", new Quote("AAPL", new BigDecimal("80"), null, BigDecimal.ZERO));

        LynchOutcome out = service.lynch(new LynchCommand("AAPL", null, null, null));

        assertThat(out.result().fairValue()).isCloseTo(100.0, within(1e-9));
        assertThat(out.result().peg()).isCloseTo(0.8, within(1e-9));
    }

    @Test
    void lynchRejectsNonPositiveEpsOrGrowth() {
        assertThatThrownBy(() -> service.lynch(new LynchCommand("AAPL", -1.0, 0.2, null)))
                .isInstanceOf(ValuationNotApplicableException.class).hasMessageContaining("EPS");
        assertThatThrownBy(() -> service.lynch(new LynchCommand("AAPL", 5.0, 0.0, null)))
                .isInstanceOf(ValuationNotApplicableException.class).hasMessageContaining("Growth");
    }

    // ---- Peer analysis and compare

    private void sixTechPeersWithPe(String subjectPe) {
        data.profiles.put("AAPL", new CompanyProfile("AAPL", "Technology", "Consumer Electronics", "Apple Inc."));
        String[] pe = {"10", "12", "14", "16", "18", "20"};
        for (int i = 0; i < pe.length; i++) {
            String symbol = "P" + i;
            data.peers.add(new Peer(symbol, "Peer " + i));
            data.metric(symbol, ValuationMetric.PE, pe[i]);
        }
        data.metric("AAPL", ValuationMetric.PE, subjectPe);
    }

    @Test
    void analyzePlacesTheSubjectAmongItsPeers() {
        sixTechPeersWithPe("9");

        PeerOutcome out = service.analyze(new PeerCommand("AAPL", ValuationMetric.PE));

        assertThat(out.sector()).isEqualTo("Technology");
        assertThat(out.value()).isEqualTo(9.0);
        assertThat(out.quartiles().q1()).isCloseTo(12.5, within(1e-9));
        assertThat(out.quartiles().median()).isCloseTo(15.0, within(1e-9));
        assertThat(out.quartiles().q3()).isCloseTo(17.5, within(1e-9));
        assertThat(out.signal()).isEqualTo(ValuationSignal.UNDERVALUED);
    }

    @Test
    void analyzeNeedsAtLeastFourPeersWithData() {
        data.profiles.put("AAPL", new CompanyProfile("AAPL", "Technology", "x", "Apple"));
        data.peers.addAll(List.of(new Peer("A", "A"), new Peer("B", "B"), new Peer("C", "C")));
        for (String s : new String[] {"A", "B", "C"}) data.metric(s, ValuationMetric.PE, "10");
        data.metric("AAPL", ValuationMetric.PE, "9");

        assertThatThrownBy(() -> service.analyze(new PeerCommand("AAPL", ValuationMetric.PE)))
                .isInstanceOf(InsufficientPeerDataException.class)
                .hasMessageContaining("market data sources may be unavailable");
    }

    @Test
    void aPeerLookupThatThrowsCountsAsNoValueAndTheAnalysisStillRuns() {
        sixTechPeersWithPe("9");
        data.peers.add(new Peer("BAD", "Broken peer"));
        data.failingMetricSymbols.add("BAD");

        PeerOutcome out = service.analyze(new PeerCommand("AAPL", ValuationMetric.PE));

        assertThat(out.quartiles().median()).isCloseTo(15.0, within(1e-9));
        assertThat(out.signal()).isEqualTo(ValuationSignal.UNDERVALUED);
    }

    @Test
    void analyzeOfATickerWithoutASectorIsNotFound() {
        assertThatThrownBy(() -> service.analyze(new PeerCommand("ZZZ", ValuationMetric.PE)))
                .isInstanceOf(TickerNotFoundException.class);
    }

    @Test
    void analyzeWhenTheSubjectHasNoMetricIsNotApplicable() {
        sixTechPeersWithPe("9");
        assertThatThrownBy(() -> service.analyze(new PeerCommand("AAPL", ValuationMetric.PB)))
                .isInstanceOf(InsufficientPeerDataException.class); // peers have no P/B either

        data.metric("P0", ValuationMetric.PB, "1").metric("P1", ValuationMetric.PB, "2")
            .metric("P2", ValuationMetric.PB, "3").metric("P3", ValuationMetric.PB, "4");
        assertThatThrownBy(() -> service.analyze(new PeerCommand("AAPL", ValuationMetric.PB)))
                .isInstanceOf(ValuationNotApplicableException.class)
                .hasMessageContaining("PB");
    }

    @Test
    void compareCombinesThePeerSignalWithTheDcfUpside() {
        sixTechPeersWithPe("9"); // UNDERVALUED
        DcfCommand dcf = new DcfCommand("AAPL", 100.0, 10.0, null, 2, List.of(new GrowthStage(2, 0.0)), 0.10, 0.0); // upside +25%

        CompareOutcome out = service.compare(new CompareCommand(new PeerCommand("AAPL", ValuationMetric.PE), dcf));

        assertThat(out.verdict()).isEqualTo(Verdict.STRONG_BUY);
        assertThat(out.price()).isEqualTo(80.0);
        assertThat(out.dcf().intrinsicValue()).isCloseTo(100.0, within(1e-9));
        assertThat(out.peer().signal()).isEqualTo(ValuationSignal.UNDERVALUED);
    }
}
