package com.finrisk.marketdata;

public record CompanyProfile(String symbol, String sector, String industry, String companyName) {

    private static final String UNKNOWN = "Unknown";

    /** What callers get when no source knows the symbol. */
    public static CompanyProfile unknown(String symbol) {
        return new CompanyProfile(symbol, UNKNOWN, UNKNOWN, symbol);
    }

    /** True for the placeholder returned by {@link #unknown(String)}. Use this instead of comparing strings. */
    public boolean isUnknown() {
        return UNKNOWN.equals(sector);
    }
}
