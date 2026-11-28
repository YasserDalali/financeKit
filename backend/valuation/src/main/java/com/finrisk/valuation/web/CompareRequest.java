package com.finrisk.valuation.web;

import com.finrisk.marketdata.ValuationMetric;
import com.finrisk.valuation.application.CompareCommand;
import com.finrisk.valuation.application.DcfCommand;
import com.finrisk.valuation.application.PeerCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Locale;

public record CompareRequest(
        @NotBlank @Pattern(regexp = DcfRequest.TICKER) String ticker,
        @NotBlank String metric,
        Double fcf,
        @Positive Double sharesOutstanding,
        Double growthRate,
        @Positive @Max(100) Integer projectionYears,
        @Valid @Size(min = 1, max = 20) List<@NotNull @Valid StageRequest> stages,
        @NotNull @Positive Double discountRate,
        @NotNull Double terminalGrowthRate) {

    CompareCommand toCommand() {
        String symbol = ticker.toUpperCase(Locale.ROOT);
        DcfCommand dcf = new DcfRequest(symbol, fcf, sharesOutstanding, growthRate, projectionYears, stages,
                discountRate, terminalGrowthRate).toCommand();
        return new CompareCommand(new PeerCommand(symbol, ValuationMetric.parse(metric)), dcf);
    }
}
