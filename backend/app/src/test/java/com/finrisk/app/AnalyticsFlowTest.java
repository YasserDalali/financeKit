package com.finrisk.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.marketdata.PriceData;
import com.finrisk.marketdata.ReferenceData;
import com.finrisk.marketdata.Sourced;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Risk, X-Ray, stress and the risk wizard end to end, on deterministic fake prices (no network). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalyticsFlowTest {
    @TestConfiguration
    static class FakeMarket {
        /** Seeded random walks; AAA moves with SPY, BBB less so. */
        @Bean @Primary
        PriceData fakePrices() {
            return new PriceData() {
                public Optional<Sourced<List<Close>>> daily(String symbol, LocalDate from, LocalDate to) {
                    Random spy = new Random(1), own = new Random(symbol.hashCode());
                    double link = symbol.equals("SPY") ? 1 : symbol.equals("AAA") ? 0.9 : 0.3, v = 100;
                    List<Close> out = new ArrayList<>();
                    for (LocalDate d = LocalDate.now().minusYears(10); !d.isAfter(LocalDate.now()); d = d.plusDays(1)) {
                        if (d.getDayOfWeek().getValue() > 5) continue;
                        double m = spy.nextGaussian() * 0.01;
                        v *= 1 + 0.0003 + link * m + (1 - link) * own.nextGaussian() * 0.01;
                        if ((from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to))) out.add(new Close(d, v));
                    }
                    return Optional.of(new Sourced<>(out, "fake", Instant.now(), false));
                }
                public Optional<Sourced<List<Close>>> riskFree(String tenor, LocalDate from, LocalDate to) { return Optional.empty(); }
            };
        }

        @Bean @Primary
        ReferenceData fakeReference() {
            return new ReferenceData() {
                public Optional<Sourced<Profile>> profile(String s) {
                    return Optional.of(new Sourced<>(new Profile(s, s + " Inc", s.startsWith("ETF") ? "UNKNOWN" : "INFORMATION_TECHNOLOGY",
                            s.startsWith("ETF") ? "FUND" : "STOCK", null, "USA"), "fake", Instant.now(), false));
                }
                public Optional<Sourced<List<com.finrisk.marketdata.Peer>>> peers(String s, int l) { return Optional.empty(); }
                public Optional<Sourced<FundHoldings>> holdings(String f) {
                    List<Holding> h = f.equals("ETFA") ? List.of(new Holding("AAA", "A", 0.5), new Holding("BBB", "B", 0.5))
                            : List.of(new Holding("AAA", "A", 0.7), new Holding("CCC", "C", 0.3));
                    return Optional.of(new Sourced<>(new FundHoldings(f, LocalDate.now(), 1.0, h), "fake", Instant.now(), false));
                }
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    JsonNode call(String token, MockHttpServletRequestBuilder req, String body, int expected) throws Exception {
        req.header("Authorization", token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(body);
        String out = mvc.perform(req).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return out.isEmpty() ? null : json.readTree(out);
    }

    @Test
    void riskLensXRayStressAndRiskFitWorkOnOneAccount() throws Exception {
        String email = "risk-" + UUID.randomUUID() + "@example.com";
        String token = "Bearer " + json.readTree(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"correct-horse-battery\",\"displayName\":\"R\"}")).andReturn().getResponse().getContentAsString()).get("token").asText();
        long acc = call(token, post("/api/v1/accounts"), "{\"accountName\":\"Risk\",\"initialDeposit\":100000}", 201).get("id").asLong();
        String suffix = String.valueOf(acc);
        for (String[] a : new String[][]{{"AAA", "STOCK"}, {"BBB", "STOCK"}, {"ETFA", "ETF"}, {"ETFB", "ETF"}}) {
            String extra = a[1].equals("STOCK") ? ",\"sector\":\"Technology\",\"exchange\":\"NYSE\"" : ",\"issuer\":\"X\",\"expenseRatio\":0.001";
            JsonNode asset = call(token, post("/api/v1/assets"), "{\"assetType\":\"" + a[1] + "\",\"symbol\":\"" + a[0] + "\",\"name\":\"" + a[0] + "\",\"currentPrice\":100" + extra + "}", 0 == 0 ? 201 : 0);
            call(token, post("/api/v1/transactions/buy"), "{\"accountId\":" + acc + ",\"assetId\":" + asset.get("id").asLong() + ",\"quantity\":100,\"unitPrice\":100}", 201);
        }

        assertThat(call(token, get("/api/v1/accounts/" + acc + "/risk"), null, 200).get("score").asDouble()).isBetween(1.0, 100.0);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/beta"), null, 200).get("portfolioBeta").asDouble()).isBetween(0.2, 1.2);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/correlation"), null, 200).get("matrix").size()).isEqualTo(4);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/drawdown"), null, 200).get("maxDrawdown").asDouble()).isLessThan(0);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/etf-overlap"), null, 200).get("pairs").get(0).get("overlap").asDouble()).isEqualTo(0.5);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/etf-look-through"), null, 200).get("exposures").get(0).get("symbol").asText()).isEqualTo("AAA");
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/monte-carlo?paths=500"), null, 200).get("bands").size()).isGreaterThan(5);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/risk-contributions"), null, 200).get("contributions").size()).isEqualTo(4);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/geography"), null, 200).get("countries").get(0).get("iso3").asText()).isEqualTo("USA");
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/costs"), null, 200).get("costs").get("weightedExpenseRatio").asDouble()).isEqualTo(0.001);
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/value-history?from=" + LocalDate.now().minusDays(30)), null, 200).get("points").size()).isGreaterThan(0);
        call(token, get("/api/v1/accounts/" + acc + "/alpha"), null, 200);
        call(token, get("/api/v1/accounts/" + acc + "/downside"), null, 200);
        call(token, get("/api/v1/accounts/" + acc + "/diversification"), null, 200);
        call(token, get("/api/v1/accounts/" + acc + "/sector-exposure"), null, 200);
        call(token, get("/api/v1/accounts/" + acc + "/portfolio"), null, 200);
        call(token, get("/api/v1/accounts/" + acc + "/profit-loss"), null, 200);

        assertThat(call(token, post("/api/v1/accounts/" + acc + "/stress"), "{\"scenarioId\":\"COVID_2020\"}", 200).get("holdings").get(0).get("method").asText()).isEqualTo("OWN_HISTORY");
        assertThat(call(token, post("/api/v1/accounts/" + acc + "/stress"), "{\"shocks\":{\"market\":-0.2}}", 200).get("portfolioReturn").asDouble()).isLessThan(0);
        assertThat(call(token, post("/api/v1/portfolios/analyze"), "{\"positions\":[{\"symbol\":\"AAA\",\"value\":1000},{\"symbol\":\"ETFA\",\"value\":1000}]}", 200)
                .get("identifiedCoverage").asDouble()).isEqualTo(1.0);

        call(token, get("/api/v1/accounts/" + acc + "/risk-fit"), null, 404);
        JsonNode q = call(token, get("/api/v1/risk-profile/questionnaire"), null, 200);
        assertThat(q.get("questions").size()).isEqualTo(15);
        StringBuilder answers = new StringBuilder();
        for (JsonNode question : q.get("questions")) {
            String id = question.get("id").asText();
            String a = id.matches("B[345]") ? "sure" : "2";
            answers.append(answers.isEmpty() ? "" : ",").append('"').append(id).append("\":\"").append(a).append('"');
        }
        JsonNode profile = call(token, put("/api/v1/accounts/" + acc + "/risk-profile"), "{\"questionnaireVersion\":1,\"answers\":{" + answers + "}}", 200);
        assertThat(profile.get("capacityScore").asDouble()).isEqualTo(50.0);
        assertThat(profile.get("willingnessScore").asDouble()).isEqualTo(35.0); // (2*0.5 + 0*0.3 + 2*0.2) / 4 * 100
        assertThat(profile.get("band").asText()).isEqualTo("LOW");
        assertThat(profile.get("limitedBy").asText()).isEqualTo("WILLINGNESS");
        assertThat(call(token, get("/api/v1/accounts/" + acc + "/risk-fit"), null, 200).get("rows").size()).isEqualTo(8);
    }
}
