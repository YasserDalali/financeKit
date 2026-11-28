package com.finrisk.valuation.application;

public class TickerNotFoundException extends RuntimeException {

    public TickerNotFoundException(String ticker) {
        super("No market data found for ticker " + ticker);
    }
}
