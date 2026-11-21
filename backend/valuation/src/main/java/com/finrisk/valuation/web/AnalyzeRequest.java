package com.finrisk.valuation.web;

import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.valuation.application.PeerCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.Locale;

public record AnalyzeRequest(
        @NotBlank @Pattern(regexp = DcfRequest.TICKER) String ticker,
        @NotBlank String metric) {

    PeerCommand toCommand() {
        return new PeerCommand(ticker.toUpperCase(Locale.ROOT), ValuationMetric.parse(metric));
    }
}
