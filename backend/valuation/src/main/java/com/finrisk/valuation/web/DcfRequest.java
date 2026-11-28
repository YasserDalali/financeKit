package com.finrisk.valuation.web;

import com.finrisk.valuation.application.DcfCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Locale;

public record DcfRequest(
        @NotBlank @Pattern(regexp = DcfRequest.TICKER) String ticker,
        Double fcf,
        @Positive Double sharesOutstanding,
        Double growthRate,
        @Positive @Max(100) Integer projectionYears,
        @Valid @Size(min = 1, max = 20) List<@NotNull @Valid StageRequest> stages,
        @NotNull @Positive Double discountRate,
        @NotNull Double terminalGrowthRate) {

    static final String TICKER = "^[A-Za-z0-9.\\-]{1,10}$";

    DcfCommand toCommand() {
        return new DcfCommand(
                ticker.toUpperCase(Locale.ROOT),
                fcf,
                sharesOutstanding,
                growthRate,
                projectionYears == null ? 10 : projectionYears,
                stages == null ? null : stages.stream().map(StageRequest::toDomain).toList(),
                discountRate,
                terminalGrowthRate);
    }
}
