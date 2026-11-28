package com.finrisk.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.springframework.context.annotation.Import(FakeMarket.class)
class PortfolioFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;

    String register(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"correct-horse-battery\",\"displayName\":\"Test\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    ResultActions call(String token, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String body) throws Exception {
        req.header("Authorization", token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(req);
    }

    @Test
    void holdingsComeFromTradeHistoryAndEachInvestorSeesOnlyTheirOwnAccounts() throws Exception {
        String alice = register("alice-" + UUID.randomUUID() + "@example.com");
        String bob = register("bob-" + UUID.randomUUID() + "@example.com");

        JsonNode created = json.readTree(call(alice, post("/api/v1/accounts"), "{\"accountName\":\"Main\",\"initialDeposit\":1000}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long account = created.get("id").asLong();
        // trades arrive from a brokerage sync (not built yet): insert them the way the sync will
        db.sql("INSERT INTO transactions(account_id, symbol, transaction_type, quantity, unit_price, total_amount, external_id) VALUES (?,?,?,?,?,?,?)")
                .params(account, "AAA", "BUY", 50, 10, 500, "t1").update();
        db.sql("INSERT INTO transactions(account_id, symbol, transaction_type, quantity, unit_price, total_amount, external_id) VALUES (?,?,?,?,?,?,?)")
                .params(account, "AAA", "SELL", 20, 12, 240, "t2").update();

        call(alice, get("/api/v1/accounts/" + account + "/transactions?type=BUY"), null).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].symbol").value("AAA"));
        call(alice, get("/api/v1/accounts/" + account + "/portfolio"), null).andExpect(jsonPath("$.holdings[0].symbol").value("AAA"))
                .andExpect(jsonPath("$.holdings[0].quantity").value(30));
        call(alice, get("/api/v1/securities/search?q=aa"), null).andExpect(status().isOk()).andExpect(jsonPath("$.query").value("aa"));

        call(bob, get("/api/v1/accounts/" + account), null).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        call(bob, get("/api/v1/accounts"), null).andExpect(jsonPath("$.totalElements").value(0));
        call(bob, get("/api/v1/data/status"), null).andExpect(status().isOk()); // open to every signed-in user
        call(alice, post("/api/v1/transactions/buy"), "{}").andExpect(status().isNotFound()); // no manual trading
    }

    @Test
    void aSampleAccountGetsARandomizedPortfolioWithTradeHistory() throws Exception {
        String token = register("sample-" + UUID.randomUUID() + "@example.com");
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 2; i++) {
            long id = json.readTree(call(token, post("/api/v1/accounts/sample"), null).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.accountName").value("Sample portfolio")).andReturn().getResponse().getContentAsString()).get("id").asLong();
            JsonNode portfolio = json.readTree(call(token, get("/api/v1/accounts/" + id + "/portfolio"), null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            org.assertj.core.api.Assertions.assertThat(portfolio.get("holdings").size()).isBetween(6, 10);
            org.assertj.core.api.Assertions.assertThat(portfolio.get("totalHoldingsValue").asDouble()).isGreaterThan(10000);
            portfolio.get("holdings").forEach(h -> seen.add(h.get("symbol").asText()));
            call(token, get("/api/v1/accounts/" + id + "/transactions"), null).andExpect(jsonPath("$.totalElements").value(portfolio.get("holdings").size()));
        }
        org.assertj.core.api.Assertions.assertThat(seen.size()).as("two samples draw different portfolios").isGreaterThan(10);
    }

    @Test
    void requestsWithoutATokenAre401AndHealthIsPublic() throws Exception {
        mvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk()).andExpect(jsonPath("$.database").value("UP"));
    }
}
