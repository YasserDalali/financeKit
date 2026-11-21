package com.finrisk.valuation.web;

import com.finrisk.valuation.application.DdmCommand;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.util.Locale;

public record DdmRequest(
        @NotBlank @Pattern(regexp = DcfRequest.TICKER) String ticker,
        @Positive Double dividendPerShare,
        @NotNull @Positive Double discountRate,
        @NotNull Double terminalGrowthRate,
        @Positive @Max(100) Integer highGrowthYears,
        Double highGrowthRate) {

    DdmCommand toCommand() {
        return new DdmCommand(ticker.toUpperCase(Locale.ROOT), dividendPerShare, discountRate,
                terminalGrowthRate, highGrowthYears, highGrowthRate);
    }
}
