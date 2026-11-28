package com.finrisk.valuation.domain;

public class InsufficientPeerDataException extends IllegalStateException {

    public InsufficientPeerDataException(String message) {
        super(message);
    }
}
