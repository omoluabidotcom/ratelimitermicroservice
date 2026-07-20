package com.omoluabidotcom.ratelimiterservice.controller;

import com.omoluabidotcom.ratelimiterservice.exception.ClientDisabledException;
import com.omoluabidotcom.ratelimiterservice.exception.ClientNotFoundException;
import com.omoluabidotcom.ratelimiterservice.exception.GlobalExceptionHandler;
import com.omoluabidotcom.ratelimiterservice.metrics.RateLimitMetrics;
import com.omoluabidotcom.ratelimiterservice.service.RateLimitDecision;
import com.omoluabidotcom.ratelimiterservice.service.RateLimitEventPublisher;
import com.omoluabidotcom.ratelimiterservice.service.RedisTokenBucketRateLimiter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RateLimitController.class)
@Import(GlobalExceptionHandler.class)
class RateLimitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RedisTokenBucketRateLimiter rateLimiter;

    @MockitoBean
    private RateLimitEventPublisher eventPublisher;

    @MockitoBean
    private RateLimitMetrics metrics;

    private Timer requestTimer;

    @BeforeEach
    void setUp() {
        requestTimer = new SimpleMeterRegistry().timer("rate_limit_request_duration_seconds");
        when(metrics.getRequestLatencyTimer()).thenReturn(requestTimer);
    }

    @Test
    void returnsAllowedResponsePublishesEventAndRecordsAllowedMetric() throws Exception {
        when(rateLimiter.checkRateLimit("client-a")).thenReturn(RateLimitDecision.allowed(9));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clientId": "client-a",
                                  "requestId": "req-1",
                                  "timestamp": "2026-07-20T00:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(true))
                .andExpect(jsonPath("$.remainingTokens").value(9))
                .andExpect(jsonPath("$.retryAfter").value(0));

        verify(eventPublisher).publishApprovedRequest(argThat(event ->
                event.clientId().equals("client-a") && event.requestId().equals("req-1") && event.remainingTokens() == 9));
        verify(metrics).recordAllowed();
        verify(metrics, never()).recordRejected();
        assertThat(requestTimer.count()).isEqualTo(1);
    }

    @Test
    void returnsRejectedResponseSkipsPublishAndRecordsRejectedMetric() throws Exception {
        when(rateLimiter.checkRateLimit("client-a")).thenReturn(RateLimitDecision.rejected(0, 750));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clientId": "client-a",
                                  "requestId": "req-2",
                                  "timestamp": "2026-07-20T00:00:00Z"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(false))
                .andExpect(jsonPath("$.remainingTokens").value(0))
                .andExpect(jsonPath("$.retryAfter").value(750));

        verify(metrics).recordRejected();
        verify(metrics, never()).recordAllowed();
        verify(eventPublisher, never()).publishApprovedRequest(any());
        assertThat(requestTimer.count()).isEqualTo(1);
    }

    @Test
    void returnsNotFoundWhenClientDoesNotExist() throws Exception {
        when(rateLimiter.checkRateLimit("missing-client")).thenThrow(new ClientNotFoundException("missing-client"));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clientId": "missing-client",
                                  "requestId": "req-3",
                                  "timestamp": "2026-07-20T00:00:00Z"
                                }
                                """))
                .andExpect(status().isNotFound());

        verify(eventPublisher, never()).publishApprovedRequest(any());
    }

    @Test
    void returnsForbiddenWhenClientIsDisabled() throws Exception {
        when(rateLimiter.checkRateLimit("client-disabled")).thenThrow(new ClientDisabledException("client-disabled"));

        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clientId": "client-disabled",
                                  "requestId": "req-4",
                                  "timestamp": "2026-07-20T00:00:00Z"
                                }
                                """))
                .andExpect(status().isForbidden());

        verify(eventPublisher, never()).publishApprovedRequest(any());
    }

    @Test
    void returnsBadRequestForInvalidPayload() throws Exception {
        mockMvc.perform(post("/rate-limit/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clientId": "",
                                  "requestId": "",
                                  "timestamp": null
                                }
                                """))
                .andExpect(status().isBadRequest());

        verify(eventPublisher, never()).publishApprovedRequest(any());
    }
}
