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
        assertThat(SecuritiesController.rank(nvidia, "XYZ", "xyz")).isEqualTo(5);
        assertThat(SecuritiesController.rank(nvidia, "NIVDIA", "nivdia")).isEqualTo(4); // typo still finds NVIDIA
        assertThat(SecuritiesController.rank(new Security("AAPL", "Apple Inc. - Common Stock", "STOCK", "NASDAQ"), "APPEL", "appel")).isEqualTo(4);
    }
}
