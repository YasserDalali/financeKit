package com.finrisk.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.springframework.context.annotation.Import(FakeMarket.class)
class HoldingsFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;

    String register() throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"h-" + UUID.randomUUID() + "@example.com\",\"password\":\"correct-horse-battery\",\"displayName\":\"T\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    org.springframework.test.web.servlet.ResultActions call(String t, MockHttpServletRequestBuilder r, String body) throws Exception {
        r.header("Authorization", t);
        if (body != null) r.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(r);
    }

    @Test
    void manualHoldingsCsvImportRenameAndDelete() throws Exception {
        db.sql("INSERT INTO securities(symbol, name, type, exchange) VALUES ('AAA','Alpha Inc','STOCK','NYSE') ON CONFLICT DO NOTHING").update();
        String me = register(), other = register();
        long id = json.readTree(call(me, post("/api/v1/accounts"), "{\"accountName\":\"Main\"}").andReturn().getResponse().getContentAsString()).get("id").asLong();
        String base = "/api/v1/accounts/" + id;

        // B1: explicit price, defaulted price (fake market has closes), future date (the fake knows every symbol, so no 404 case here)
        call(me, post(base + "/holdings"), "{\"symbol\":\"aaa\",\"quantity\":10,\"unitPrice\":50,\"date\":\"2025-01-02\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.symbol").value("AAA")).andExpect(jsonPath("$.totalAmount").value(500.0));
        call(me, post(base + "/holdings"), "{\"symbol\":\"AAA\",\"quantity\":5}").andExpect(status().isCreated());
        call(me, post(base + "/holdings"), "{\"symbol\":\"AAA\",\"quantity\":5,\"unitPrice\":1,\"date\":\"" + LocalDate.now().plusDays(2) + "\"}").andExpect(status().isBadRequest());
        call(other, post(base + "/holdings"), "{\"symbol\":\"AAA\",\"quantity\":5,\"unitPrice\":1}").andExpect(status().isNotFound());
        call(me, get(base + "/portfolio"), null).andExpect(jsonPath("$.holdings[0].quantity").value(15));

        // B2: CSV, dry run first; bad rows skipped, good rows kept; oversell rejected
        String csv = "date,symbol,side,quantity,price\n2025-02-03,AAA,BUY,5,60\n2025-02-04,AAA,SELL,100,61\nnope,AAA,BUY,1,1\n2025-02-06,AAA,SELL,5,62\n";
        MockMultipartFile file = new MockMultipartFile("file", "t.csv", "text/csv", csv.getBytes());
        call(me, multipart(base + "/import").file(file).param("dryRun", "true"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2)).andExpect(jsonPath("$.dryRun").value(true)).andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[0].row").value(3));
        call(me, get(base + "/transactions"), null).andExpect(jsonPath("$.totalElements").value(2));
        call(me, multipart(base + "/import").file(file), null).andExpect(jsonPath("$.imported").value(2));
        call(me, get(base + "/transactions"), null).andExpect(jsonPath("$.totalElements").value(4));
        call(me, multipart(base + "/import").file(new MockMultipartFile("file", "b.csv", "text/csv", "a,b\n1,2\n".getBytes())), null).andExpect(status().isBadRequest());

        // B3 + B5
        call(me, patch(base), "{\"accountName\":\"Retirement\"}").andExpect(jsonPath("$.accountName").value("Retirement"));
        call(me, get("/api/v1/securities/search?q=AAA"), null).andExpect(status().isOk());
        call(me, delete(base + "/holdings/AAA"), null).andExpect(status().isNoContent());
        call(me, delete(base + "/holdings/AAA"), null).andExpect(status().isNotFound());
        call(other, delete(base), null).andExpect(status().isNotFound());
        call(me, delete(base), null).andExpect(status().isNoContent());
        call(me, get(base), null).andExpect(status().isNotFound());

        // B4: a plain investor can read the data status
        call(me, get("/api/v1/data/status"), null).andExpect(status().isOk());
    }
}
