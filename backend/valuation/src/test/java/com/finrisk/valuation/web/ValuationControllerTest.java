package com.finrisk.valuation.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finrisk.marketdata.Quote;
import com.finrisk.valuation.application.ValuationService;
import com.finrisk.valuation.support.FakeMarketData;
import org.junit.jupiter.api.BeforeEach;
import org.hamcrest.Matcher;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ValuationControllerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** json-path may hand back a BigDecimal, which hamcrest's closeTo(double) does not match; read the number ourselves. */
    private static ResultMatcher jsonNumber(String pointer, Matcher<Double> matcher) {
        return result -> MatcherAssert.assertThat(
                MAPPER.readTree(result.getResponse().getContentAsString()).at(pointer).asDouble(), matcher);
    }

    private final FakeMarketData data = new FakeMarketData();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        data.quotes.put("AAPL", new Quote("AAPL", new BigDecimal("80"), new BigDecimal("10"), new BigDecimal("2.0")));
        data.quotes.put("NVDA", new Quote("NVDA", new BigDecimal("100"), null, BigDecimal.ZERO));
        mvc = MockMvcBuilders
                .standaloneSetup(new ValuationController(new ValuationService(data)))
                .setControllerAdvice(new ValuationExceptionHandler())
                .build();
    }

    private ResultActions postJson(String path, String json) throws Exception {
        return mvc.perform(post("/api/v1/valuation/" + path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void dcfReturnsTheComputedValuation() throws Exception {
        postJson("dcf", """
                {"ticker":"aapl","fcf":100,"sharesOutstanding":10,"projectionYears":2,"growthRate":0,
                 "discountRate":0.10,"terminalGrowthRate":0}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticker").value("AAPL"))
                .andExpect(jsonPath("$.price").value(80.0))
                .andExpect(jsonNumber("/result/intrinsicValue", closeTo(100.0, 1e-9)))
                .andExpect(jsonNumber("/result/upside", closeTo(0.25, 1e-9)));
    }

    @Test
    void ddmReturnsTheModelUsed() throws Exception {
        postJson("ddm", """
                {"ticker":"AAPL","discountRate":0.08,"terminalGrowthRate":0.03}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("gordon"))
                .andExpect(jsonNumber("/result/intrinsicValue", closeTo(41.2, 1e-9)));
    }

    @Test
    void aDiscountRateThatIsNotAboveTerminalGrowthIsABadRequest() throws Exception {
        postJson("dcf", """
                {"ticker":"AAPL","fcf":100,"sharesOutstanding":10,"discountRate":0.02,"terminalGrowthRate":0.03}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("discountRate must be greater than terminalGrowthRate"));
    }

    @Test
    void beanValidationFailuresListTheOffendingFields() throws Exception {
        postJson("dcf", """
                {"ticker":"AA PL","discountRate":-1,"terminalGrowthRate":0}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.fields[*].field").value(hasItem("ticker")))
                .andExpect(jsonPath("$.details.fields[*].field").value(hasItem("discountRate")));
    }

    @Test
    void aNullStageIsABadRequestNotAServerError() throws Exception {
        postJson("dcf", """
                {"ticker":"AAPL","stages":[null],"discountRate":0.09,"terminalGrowthRate":0.025}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void aStageWithoutARateIsABadRequest() throws Exception {
        postJson("dcf", """
                {"ticker":"AAPL","stages":[{"years":5}],"discountRate":0.09,"terminalGrowthRate":0.025}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void malformedJsonAndUnknownMetricsAreBadRequests() throws Exception {
        postJson("dcf", "{not json").andExpect(status().isBadRequest());
        postJson("analyze", """
                {"ticker":"AAPL","metric":"roe"}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("roe")));
    }

    @Test
    void anUnknownTickerIs404() throws Exception {
        postJson("dcf", """
                {"ticker":"ZZZ","fcf":100,"sharesOutstanding":10,"discountRate":0.10,"terminalGrowthRate":0}""")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TICKER_NOT_FOUND"));
    }

    @Test
    void aModelThatDoesNotApplyIs422() throws Exception {
        postJson("ddm", """
                {"ticker":"NVDA","discountRate":0.08,"terminalGrowthRate":0.03}""")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NOT_APPLICABLE"));
    }
}
