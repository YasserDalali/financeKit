package com.finrisk.marketdata;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CompanyProfileTest {

    @Test
    void unknownProfileUsesTheSymbolAsNameAndUnknownSectorAndIndustry() {
        CompanyProfile p = CompanyProfile.unknown("ZZZ");
        assertThat(p).isEqualTo(new CompanyProfile("ZZZ", "Unknown", "Unknown", "ZZZ"));
    }
}
