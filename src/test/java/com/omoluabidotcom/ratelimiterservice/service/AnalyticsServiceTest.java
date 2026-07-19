package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsClientResponse;
import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsSummaryResponse;
import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsTrendResponse;
import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import com.omoluabidotcom.ratelimiterservice.repository.ApprovedRequestRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyticsServiceTest {

    private final ApprovedRequestRepository approvedRequestRepository = Mockito.mock(ApprovedRequestRepository.class);
    private final AnalyticsService analyticsService = new AnalyticsService(approvedRequestRepository);

    @Test
    void returnsClientAnalytics() {
        Mockito.when(approvedRequestRepository.findByClientId("client-a")).thenReturn(List.of(
                approvedRequest("client-a", "r1", "2026-07-19T10:00:00Z", 4L, 10L),
                approvedRequest("client-a", "r2", "2026-07-19T11:00:00Z", 6L, 11L)
        ));

        AnalyticsClientResponse response = analyticsService.getClientAnalytics("client-a");

        assertThat(response.clientId()).isEqualTo("client-a");
        assertThat(response.totalRequests()).isEqualTo(2);
        assertThat(response.allowedRequests()).isEqualTo(2);
        assertThat(response.rejectedRequests()).isZero();
        assertThat(response.averageLatencyMillis()).isEqualTo(5.0d);
    }

    @Test
    void returnsSummaryAnalytics() {
        Mockito.when(approvedRequestRepository.findAll()).thenReturn(List.of(
                approvedRequest("client-a", "r1", "2026-07-19T10:00:00Z", 4L, 10L),
                approvedRequest("client-b", "r2", "2026-07-19T11:00:00Z", 6L, 11L),
                approvedRequest("client-a", "r3", "2026-07-18T09:00:00Z", 8L, 12L)
        ));

        AnalyticsSummaryResponse response = analyticsService.getSummary();

        assertThat(response.totalRequests()).isEqualTo(3);
        assertThat(response.allowedRequests()).isEqualTo(3);
        assertThat(response.rejectedRequests()).isZero();
        assertThat(response.totalDistinctClients()).isEqualTo(2);
    }

    @Test
    void returnsTrendAnalytics() {
        Mockito.when(approvedRequestRepository.findAll()).thenReturn(List.of(
                approvedRequest("client-a", "r1", "2026-07-18T10:00:00Z", 4L, 10L),
                approvedRequest("client-b", "r2", "2026-07-19T11:00:00Z", 6L, 11L),
                approvedRequest("client-c", "r3", "2026-07-19T12:00:00Z", 8L, 12L)
        ));

        AnalyticsTrendResponse response = analyticsService.getTrends();

        assertThat(response.trendPoints()).hasSize(2);
        assertThat(response.trendPoints().get(0).day()).isEqualTo("2026-07-18");
        assertThat(response.trendPoints().get(0).totalRequests()).isEqualTo(1);
        assertThat(response.trendPoints().get(1).day()).isEqualTo("2026-07-19");
        assertThat(response.trendPoints().get(1).totalRequests()).isEqualTo(2);
    }

    private static ApprovedRequest approvedRequest(String clientId, String requestId, String timestamp, Long latency, Long remainingTokens) {
        ApprovedRequest approvedRequest = new ApprovedRequest();
        approvedRequest.setClientId(clientId);
        approvedRequest.setRequestId(requestId);
        approvedRequest.setTimestamp(Instant.parse(timestamp));
        approvedRequest.setLatency(latency);
        approvedRequest.setRemainingTokens(remainingTokens);
        return approvedRequest;
    }
}

