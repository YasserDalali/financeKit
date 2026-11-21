package com.finrisk.valuation.web;

import com.finrisk.valuation.domain.GrowthStage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StageRequest(@Positive @Max(100) int years, @NotNull Double rate) {

    GrowthStage toDomain() {
        return new GrowthStage(years, rate);
    }
}
