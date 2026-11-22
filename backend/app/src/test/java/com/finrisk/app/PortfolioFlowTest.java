package com.finrisk.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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
class PortfolioFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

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

    long id(ResultActions r) throws Exception {
        JsonNode n = json.readTree(r.andReturn().getResponse().getContentAsString());
        return n.get("id").asLong();
    }

    @Test
    void anInvestorTradesAndOnlySeesTheirOwnAccounts() throws Exception {
        String alice = register("alice-" + UUID.randomUUID() + "@example.com");
        String bob = register("bob-" + UUID.randomUUID() + "@example.com");

        long account = id(call(alice, post("/api/v1/accounts"), "{\"accountName\":\"Main\",\"initialDeposit\":1000}").andExpect(status().isCreated()));
        long asset = id(call(alice, post("/api/v1/assets"), "{\"assetType\":\"STOCK\",\"symbol\":\"TST" + (account % 1000) + "\",\"name\":\"Test Co\",\"currentPrice\":10,\"sector\":\"Technology\",\"exchange\":\"NASDAQ\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.assetType").value("STOCK")));

        call(alice, post("/api/v1/transactions/buy"), "{\"accountId\":" + account + ",\"assetId\":" + asset + ",\"quantity\":50,\"unitPrice\":10}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.totalAmount").value(500.0));
        call(alice, post("/api/v1/transactions/buy"), "{\"accountId\":" + account + ",\"assetId\":" + asset + ",\"quantity\":100,\"unitPrice\":10}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
        call(alice, post("/api/v1/transactions/sell"), "{\"accountId\":" + account + ",\"assetId\":" + asset + ",\"quantity\":60,\"unitPrice\":10}")
                .andExpect(status().isConflict());
        call(alice, post("/api/v1/transactions/sell"), "{\"accountId\":" + account + ",\"assetId\":" + asset + ",\"quantity\":20,\"unitPrice\":12}")
                .andExpect(status().isCreated());

        call(alice, get("/api/v1/accounts/" + account), null).andExpect(jsonPath("$.cashBalance").value(740.0));
        call(alice, get("/api/v1/accounts/" + account + "/transactions?type=BUY"), null).andExpect(jsonPath("$.totalElements").value(1));
        call(alice, post("/api/v1/accounts/" + account + "/withdraw"), "{\"amount\":10000}").andExpect(status().isConflict());

        call(bob, get("/api/v1/accounts/" + account), null).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        call(bob, get("/api/v1/accounts"), null).andExpect(jsonPath("$.totalElements").value(0));
        call(bob, put("/api/v1/assets/" + asset + "/price"), "{\"price\":11}").andExpect(status().isForbidden());
    }

    @Test
    void requestsWithoutATokenAre401AndHealthIsPublic() throws Exception {
        mvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk()).andExpect(jsonPath("$.database").value("UP"));
    }
}
