package com.finrisk.valuation.application;

/** The ticker exists but this model cannot value it (no dividend, negative cash flow, missing metric). */
public class ValuationNotApplicableException extends RuntimeException {

    public ValuationNotApplicableException(String message) {
        super(message);
    }
}
