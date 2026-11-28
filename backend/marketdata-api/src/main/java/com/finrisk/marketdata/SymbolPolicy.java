package com.finrisk.marketdata;

import java.util.Locale;
import java.util.regex.Pattern;

/** The one rule for what may be sent to a vendor as a symbol. Keeps junk and URL tricks out of requests. */
public final class SymbolPolicy {

    private static final Pattern VALID = Pattern.compile("^[A-Za-z0-9.\\-^=]{1,15}$");

    private SymbolPolicy() {}

    public static boolean isValid(String symbol) {
        return symbol != null && VALID.matcher(symbol.trim()).matches();
    }

    /** Call only after {@link #isValid}. */
    public static String normalize(String symbol) {
        return symbol.trim().toUpperCase(Locale.ROOT);
    }
}
