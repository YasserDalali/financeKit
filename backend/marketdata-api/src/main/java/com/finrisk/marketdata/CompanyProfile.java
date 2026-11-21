package com.finrisk.marketdata;

public record CompanyProfile(String symbol, String sector, String industry, String companyName) {

    /** What callers get when no source knows the symbol. */
    public static CompanyProfile unknown(String symbol) {
        return new CompanyProfile(symbol, "Unknown", "Unknown", symbol);
    }
}
