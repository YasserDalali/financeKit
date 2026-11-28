package com.finrisk.marketdata;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CompanyProfileTest {

    @Test
    void unknownProfileUsesTheSymbolAsNameAndUnknownSectorAndIndustry() {
        CompanyProfile p = CompanyProfile.unknown("ZZZ");
        assertThat(p).isEqualTo(new CompanyProfile("ZZZ", "Unknown", "Unknown", "ZZZ"));
    }

    @Test
    void theUnknownPlaceholderReportsItselfAndARealProfileDoesNot() {
        assertThat(CompanyProfile.unknown("ZZZ").isUnknown()).isTrue();
        assertThat(new CompanyProfile("AAPL", "Technology", "Consumer Electronics", "Apple Inc.").isUnknown()).isFalse();
    }
}
