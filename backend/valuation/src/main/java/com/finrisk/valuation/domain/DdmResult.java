package com.finrisk.valuation.domain;

public record DdmResult(double intrinsicValue, double pvDividends, double pvTerminal, Double upside) {}
