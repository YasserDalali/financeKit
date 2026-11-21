package com.finrisk.valuation.application;

import com.finrisk.marketdata.CompanyProfile;
import com.finrisk.marketdata.Fundamentals;
import com.finrisk.marketdata.MarketData;
import com.finrisk.marketdata.Peer;
import com.finrisk.marketdata.Quote;
import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.valuation.domain.DcfInput;
import com.finrisk.valuation.domain.InsufficientPeerDataException;
import com.finrisk.valuation.domain.DcfModel;
import com.finrisk.valuation.domain.DcfResult;
import com.finrisk.valuation.domain.DdmInput;
import com.finrisk.valuation.domain.DdmModel;
import com.finrisk.valuation.domain.GrowthStage;
import com.finrisk.valuation.domain.LynchInput;
import com.finrisk.valuation.domain.LynchModel;
import com.finrisk.valuation.domain.PeerStats;
import com.finrisk.valuation.domain.Rates;
import com.finrisk.valuation.domain.Verdict;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Valuation use cases. Talks to market data only through the MarketData port. */
@Service
public class ValuationService {

    private static final Logger log = LoggerFactory.getLogger(ValuationService.class);
    private static final int PEER_LIMIT = 50;

    private final MarketData marketData;

    public ValuationService(MarketData marketData) {
        this.marketData = marketData;
    }

    public DcfOutcome dcf(DcfCommand c) {
        Rates.requireDiscountAboveTerminal(c.discountRate(), c.terminalGrowthRate());
        Quote quote = requireQuote(c.ticker());

        Double fcf = c.fcf();
        Double shares = c.sharesOutstanding();
        if (fcf == null || shares == null) {
            Fundamentals f = marketData.fetchFundamentals(c.ticker()).orElse(null);
            if (f != null) {
                if (fcf == null) fcf = number(f.freeCashFlow());
                if (shares == null) shares = number(f.sharesOutstanding());
            }
        }
        if (shares == null) shares = number(quote.sharesOutstanding());
        if (fcf == null || shares == null || fcf <= 0 || shares <= 0) {
            throw new ValuationNotApplicableException(
                    "DCF needs a positive free cash flow and share count for " + c.ticker());
        }

        List<GrowthStage> stages = c.stages() != null && !c.stages().isEmpty()
                ? c.stages()
                : List.of(new GrowthStage(c.projectionYears(), c.growthRate() == null ? 0.0 : c.growthRate()));
        Double price = number(quote.price());
        DcfResult result = DcfModel.compute(new DcfInput(
                fcf, shares, stages, c.discountRate(), c.terminalGrowthRate(), price));
        return new DcfOutcome(c.ticker(), price, result);
    }

    public DdmOutcome ddm(DdmCommand c) {
        Rates.requireDiscountAboveTerminal(c.discountRate(), c.terminalGrowthRate());
        Quote quote = requireQuote(c.ticker());

        Double dividend = c.dividendPerShare() != null ? c.dividendPerShare() : number(quote.lastDividend());
        if (dividend == null || dividend <= 0) {
            throw new ValuationNotApplicableException(
                    "No dividend available for " + c.ticker() + "; DDM does not apply");
        }
        Double price = number(quote.price());
        var result = DdmModel.compute(new DdmInput(
                dividend, c.discountRate(), c.terminalGrowthRate(), c.highGrowthYears(), c.highGrowthRate(), price));
        return new DdmOutcome(c.ticker(), price, dividend,
                c.highGrowthYears() != null ? "two-stage" : "gordon", result);
    }

    public LynchOutcome lynch(LynchCommand c) {
        Quote quote = requireQuote(c.ticker());

        Double eps = c.eps();
        Double growth = c.growthRate();
        if (eps == null || growth == null) {
            Fundamentals f = marketData.fetchFundamentals(c.ticker()).orElseThrow(() ->
                    new ValuationNotApplicableException("EPS data unavailable for " + c.ticker()));
            if (eps == null) eps = number(f.eps());
            if (growth == null) growth = number(f.epsGrowth());
        }
        if (eps == null || !(eps > 0)) {
            throw new ValuationNotApplicableException("EPS must be positive for Lynch fair value");
        }
        if (growth == null || !(growth > 0)) {
            throw new ValuationNotApplicableException("Growth rate must be positive for Lynch fair value");
        }

        Double price = number(quote.price());
        double dividend = c.dividendPerShare() != null ? c.dividendPerShare()
                : quote.lastDividend() != null ? quote.lastDividend().doubleValue() : 0.0;
        double dividendYield = price != null && price > 0 ? dividend / price : 0.0;
        var result = LynchModel.compute(new LynchInput(eps, growth, price, dividendYield));
        return new LynchOutcome(c.ticker(), price, eps, growth, result);
    }

    public PeerOutcome analyze(PeerCommand c) {
        CompanyProfile profile = marketData.fetchProfile(c.ticker());
        if (profile.isUnknown()) {
            throw new TickerNotFoundException(c.ticker());
        }
        PeerStats stats;
        try {
            stats = PeerStats.of(peerMetrics(profile.sector(), c.metric()));
        } catch (InsufficientPeerDataException e) {
            throw new InsufficientPeerDataException(
                    e.getMessage() + " (market data sources may be unavailable or rate limited)");
        }
        double value = marketData.fetchMetric(c.ticker(), c.metric()).map(BigDecimal::doubleValue).orElseThrow(() ->
                new ValuationNotApplicableException("Metric " + c.metric() + " not available for " + c.ticker()));
        return new PeerOutcome(c.ticker(), profile.sector(), c.metric(), value, stats.quartiles(), stats.signal(value));
    }

    public CompareOutcome compare(CompareCommand c) {
        PeerOutcome peer = analyze(c.peer());
        DcfOutcome dcf = dcf(c.dcf());
        return new CompareOutcome(peer, dcf.price(), dcf.result(), Verdict.of(peer.signal(), dcf.result().upside()));
    }

    private Quote requireQuote(String ticker) {
        return marketData.fetchQuote(ticker).orElseThrow(() -> new TickerNotFoundException(ticker));
    }

    /** One metric lookup per peer, in parallel on virtual threads. A peer that fails or has no value counts as null. */
    private List<Double> peerMetrics(String sector, ValuationMetric metric) {
        List<Peer> peers = marketData.fetchPeers(sector, PEER_LIMIT);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Double>> futures = peers.stream()
                    .map(p -> executor.submit(() ->
                            marketData.fetchMetric(p.symbol(), metric).map(BigDecimal::doubleValue).orElse(null)))
                    .toList();
            List<Double> values = new ArrayList<>();
            for (int i = 0; i < futures.size(); i++) {
                try {
                    values.add(futures.get(i).get());
                } catch (ExecutionException e) {
                    log.warn("peer metric lookup failed for {} {}: {}", peers.get(i).symbol(), metric,
                            e.getCause() != null ? e.getCause().getClass().getSimpleName() : "unknown");
                    values.add(null);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while loading peer data", e);
                }
            }
            return values;
        }
    }

    private static Double number(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }
}
