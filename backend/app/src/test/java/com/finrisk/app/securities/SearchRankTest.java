package com.finrisk.app.securities;

import com.finrisk.app.securities.SecuritiesController.Security;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearchRankTest {
    final Security nvidia = new Security("NVDA", "NVIDIA Corporation - Common Stock", "STOCK", "NASDAQ");
    final Security other = new Security("NVDX", "T-Rex 2X Long NVIDIA Daily Target ETF", "FUND", "CBOE BZX");

    @Test
    void typingPartOfANameFindsTheCompanyFirst() {
        assertThat(SecuritiesController.rank(nvidia, "NVID", "nvid")).isEqualTo(2); // a name word starts with the query
        assertThat(SecuritiesController.rank(other, "NVID", "nvid")).isEqualTo(2);
        assertThat(SecuritiesController.rank(nvidia, "NVDA", "nvda")).isZero();
        assertThat(SecuritiesController.rank(nvidia, "NV", "nv")).isEqualTo(1);
        assertThat(SecuritiesController.rank(nvidia, "XYZ", "xyz")).isEqualTo(4);
    }
}
