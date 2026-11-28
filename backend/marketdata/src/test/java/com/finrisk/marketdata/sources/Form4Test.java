package com.finrisk.marketdata.sources;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Form4Test {
    static final String XML = """
            <ownershipDocument>
              <reportingOwner><reportingOwnerId><rptOwnerName>Cook Timothy D</rptOwnerName></reportingOwnerId>
                <reportingOwnerRelationship><isDirector>1</isDirector><isOfficer>1</isOfficer><officerTitle>CEO</officerTitle></reportingOwnerRelationship>
              </reportingOwner>
              <nonDerivativeTable><nonDerivativeTransaction>
                <transactionDate><value>2026-10-02</value></transactionDate>
                <transactionCoding><transactionCode>S</transactionCode></transactionCoding>
                <transactionAmounts><transactionShares><value>1000</value></transactionShares>
                  <transactionPricePerShare><value>231.5</value></transactionPricePerShare>
                  <transactionAcquiredDisposedCode><value>D</value></transactionAcquiredDisposedCode></transactionAmounts>
                <postTransactionAmounts><sharesOwnedFollowingTransaction><value>3280000</value></sharesOwnedFollowingTransaction></postTransactionAmounts>
              </nonDerivativeTransaction></nonDerivativeTable>
            </ownershipDocument>""";

    @Test
    void aSaleIsParsedWithItsOwnerAndRole() {
        var t = Form4.parse(XML);
        assertThat(t).hasSize(1);
        assertThat(t.get(0).insider()).isEqualTo("Cook Timothy D");
        assertThat(t.get(0).code()).isEqualTo("S");
        assertThat(t.get(0).acquired()).isFalse();
        assertThat(t.get(0).price()).isEqualTo(231.5);
        assertThat(t.get(0).role()).isEqualTo("Director");
    }
}
