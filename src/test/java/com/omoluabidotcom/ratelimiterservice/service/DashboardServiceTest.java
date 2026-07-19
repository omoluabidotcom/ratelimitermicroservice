package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsSummaryResponse;
import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsTrendResponse;
import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import com.omoluabidotcom.ratelimiterservice.domain.Client;
import com.omoluabidotcom.ratelimiterservice.repository.ApprovedRequestRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DashboardServiceTest {

    private final AnalyticsService analyticsService = Mockito.mock(AnalyticsService.class);
    private final ApprovedRequestRepository approvedRequestRepository = Mockito.mock(ApprovedRequestRepository.class);
    private final ClientService clientService = Mockito.mock(ClientService.class);
    private final DashboardService dashboardService = new DashboardService(analyticsService, approvedRequestRepository, clientService);

    @Test
    void buildsDashboardSnapshot() {
        Mockito.when(analyticsService.getSummary()).thenReturn(new AnalyticsSummaryResponse(
                4, 4, 0, 5.0d, 2, 3, 4, 5));
        Mockito.when(analyticsService.getTrends()).thenReturn(new AnalyticsTrendResponse(List.of(
                new AnalyticsTrendResponse.TrendPoint("2026-07-18", 1, 1, 0),
                new AnalyticsTrendResponse.TrendPoint("2026-07-19", 3, 3, 0)
        )));
        Mockito.when(approvedRequestRepository.findAll()).thenReturn(List.of(
                approved("client-a", "req-1", Instant.now().minusSeconds(10), 2L, 14L),
                approved("client-a", "req-2", Instant.now().minusSeconds(40), 4L, 13L),
                approved("client-b", "req-3", Instant.now().minusSeconds(120), 6L, 8L),
                approved("client-b", "req-4", Instant.now().minusSeconds(300), 8L, 7L)
        ));
        Mockito.when(clientService.findAll()).thenReturn(List.of(
                client("client-a", "Client A", 20, true),
                client("client-b", "Client B", 15, true)
        ));

        DashboardService.DashboardSnapshot snapshot = dashboardService.snapshot();

        assertThat(snapshot.currentUsage()).isEqualTo(2);
        assertThat(snapshot.remainingQuota()).isEqualTo(22);
        assertThat(snapshot.averageLatencyMillis()).isEqualTo(5.0d);
        assertThat(snapshot.dailyUsage()).isEqualTo(3);
        assertThat(snapshot.monthlyUsage()).isEqualTo(5);
        assertThat(snapshot.trendPoints()).hasSize(2);
        assertThat(snapshot.topClients()).hasSize(2);
        assertThat(snapshot.topClients().get(0).clientId()).isEqualTo("client-a");
    }

    private static ApprovedRequest approved(String clientId, String requestId, Instant timestamp, Long latency, Long remainingTokens) {
        ApprovedRequest approved = new ApprovedRequest();
        approved.setClientId(clientId);
        approved.setRequestId(requestId);
        approved.setTimestamp(timestamp);
        approved.setLatency(latency);
        approved.setRemainingTokens(remainingTokens);
        return approved;
    }

    private static Client client(String clientId, String name, int burstCapacity, boolean enabled) {
        Client client = new Client();
        client.setClientId(clientId);
        client.setClientName(name);
        client.setBurstCapacity(burstCapacity);
        client.setEnabled(enabled);
        return client;
    }
}
