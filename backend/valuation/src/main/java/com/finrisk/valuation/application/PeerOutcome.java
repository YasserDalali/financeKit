package com.finrisk.valuation.application;

import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.valuation.domain.PeerStats;
import com.finrisk.valuation.domain.ValuationSignal;

public record PeerOutcome(
        String ticker,
        String sector,
        ValuationMetric metric,
        double value,
        PeerStats.Quartiles quartiles,
        ValuationSignal signal) {}
