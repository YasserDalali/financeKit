package com.finrisk.valuation.domain;

/** {@code pvTerminal} is the present value of the terminal value. {@code upside} is null when no price is known. */
public record DcfResult(double intrinsicValue, double pvTerminal, double pvFcf, Double upside) {}
