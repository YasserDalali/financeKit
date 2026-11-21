package com.finrisk.marketdata.source;

/** A source could not answer (network, rate limit, bad key, vendor error). Message must be free of URLs and keys. */
public class SourceUnavailableException extends RuntimeException {

    public SourceUnavailableException(String message) {
        super(message);
    }
}
