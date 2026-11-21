package com.finrisk.valuation.web;

import com.finrisk.valuation.application.LynchCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.Locale;

public record LynchRequest(
        @NotBlank @Pattern(regexp = DcfRequest.TICKER) String ticker,
        Double eps,
        Double growthRate,
        @PositiveOrZero Double dividendPerShare) {

    LynchCommand toCommand() {
        return new LynchCommand(ticker.toUpperCase(Locale.ROOT), eps, growthRate, dividendPerShare);
    }
}
