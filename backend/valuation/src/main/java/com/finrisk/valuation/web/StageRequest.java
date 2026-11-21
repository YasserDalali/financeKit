package com.finrisk.valuation.web;

import com.finrisk.valuation.domain.GrowthStage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

public record StageRequest(@Positive @Max(100) int years, double rate) {

    GrowthStage toDomain() {
        return new GrowthStage(years, rate);
    }
}
