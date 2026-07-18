package com.omoluabidotcom.ratelimiterservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.omoluabidotcom.ratelimiterservice.exception.ClientDisabledException;
import com.omoluabidotcom.ratelimiterservice.exception.ClientNotFoundException;
import com.omoluabidotcom.ratelimiterservice.service.RateLimitDecision;
import com.omoluabidotcom.ratelimiterservice.service.RedisTokenBucketRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RateLimitController.class)
class RateLimitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private RedisTokenBucketRateLimiter rateLimiter;

    @Test
    void checkReturnsAllowedDecision() throws Exception {
        when(rateLimiter.checkRateLimit("client-a")).thenReturn(RateLimitDecision.allowed(42));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest("client-a"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(true))
                .andExpect(jsonPath("$.remainingTokens").value(42))
                .andExpect(jsonPath("$.retryAfter").value(0));
    }

    @Test
    void checkReturnsRejectedDecision() throws Exception {
        when(rateLimiter.checkRateLimit("client-a")).thenReturn(RateLimitDecision.rejected(0, 1000));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest("client-a"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(false))
                .andExpect(jsonPath("$.remainingTokens").value(0))
                .andExpect(jsonPath("$.retryAfter").value(1000));
    }

    @Test
    void invalidRequestReturnsValidationError() throws Exception {
        Map<String, Object> invalidRequest = Map.of(
                "clientId", "",
                "requestId", "req-1",
                "timestamp", Instant.now().toString()
        );

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/rate-limit/check"))
                .andExpect(jsonPath("$.validationErrors").isArray());
    }

    @Test
    void invalidClientReturnsNotFoundError() throws Exception {
        when(rateLimiter.checkRateLimit("missing-client")).thenThrow(new ClientNotFoundException("missing-client"));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest("missing-client"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Client not found: missing-client"))
                .andExpect(jsonPath("$.path").value("/rate-limit/check"));
    }

    @Test
    void disabledClientReturnsForbiddenError() throws Exception {
        when(rateLimiter.checkRateLimit("disabled-client")).thenThrow(new ClientDisabledException("disabled-client"));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest("disabled-client"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Client is disabled: disabled-client"))
                .andExpect(jsonPath("$.path").value("/rate-limit/check"));
    }

    private static RateLimitCheckRequest validRequest(String clientId) {
        return new RateLimitCheckRequest(clientId, "req-1", Instant.parse("2026-07-18T12:00:00Z"));
    }
}

