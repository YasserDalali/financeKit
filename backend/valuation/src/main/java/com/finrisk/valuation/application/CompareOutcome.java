package com.finrisk.valuation.application;

import com.finrisk.valuation.domain.DcfResult;
import com.finrisk.valuation.domain.Verdict;

public record CompareOutcome(PeerOutcome peer, Double price, DcfResult dcf, Verdict verdict) {}
