package com.finrisk.valuation.application;

import com.finrisk.marketdata.ValuationMetric;

public record PeerCommand(String ticker, ValuationMetric metric) {}
