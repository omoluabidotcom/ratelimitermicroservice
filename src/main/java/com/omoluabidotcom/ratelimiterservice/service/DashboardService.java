package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsSummaryResponse;
import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsTrendResponse;
import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import com.omoluabidotcom.ratelimiterservice.domain.Client;
import com.omoluabidotcom.ratelimiterservice.repository.ApprovedRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final int TOP_CLIENT_LIMIT = 5;

    private final AnalyticsService analyticsService;
    private final ApprovedRequestRepository approvedRequestRepository;
    private final ClientService clientService;

    public DashboardService(
            AnalyticsService analyticsService,
            ApprovedRequestRepository approvedRequestRepository,
            ClientService clientService) {
        this.analyticsService = analyticsService;
        this.approvedRequestRepository = approvedRequestRepository;
        this.clientService = clientService;
    }

    public DashboardSnapshot snapshot() {
        AnalyticsSummaryResponse summary = analyticsService.getSummary();
        AnalyticsTrendResponse trends = analyticsService.getTrends();
        List<ApprovedRequest> approvedRequests = approvedRequestRepository.findAll();
        List<Client> clients = clientService.findAll();

        long currentUsage = countSince(approvedRequests, Instant.now().minus(1, ChronoUnit.MINUTES));
        long remainingQuota = calculateRemainingQuota(clients, approvedRequests);
        List<TopClientRow> topClients = topClients(approvedRequests, clients);

        return new DashboardSnapshot(
                currentUsage,
                remainingQuota,
                summary.averageLatencyMillis(),
                summary.dailyUsage(),
                summary.monthlyUsage(),
                trends.trendPoints(),
                topClients
        );
    }

    private long calculateRemainingQuota(List<Client> clients, List<ApprovedRequest> approvedRequests) {
        Map<String, ApprovedRequest> latestByClient = approvedRequests.stream()
                .filter(Objects::nonNull)
                .filter(request -> request.getClientId() != null)
                .collect(Collectors.toMap(
                        ApprovedRequest::getClientId,
                        Function.identity(),
                        (left, right) -> left.getTimestamp().isAfter(right.getTimestamp()) ? left : right
                ));

        return clients.stream()
                .filter(client -> Boolean.TRUE.equals(client.getEnabled()))
                .mapToLong(client -> {
                    ApprovedRequest latest = latestByClient.get(client.getClientId());
                    if (latest != null && latest.getRemainingTokens() != null) {
                        return Math.max(latest.getRemainingTokens(), 0L);
                    }
                    return client.getBurstCapacity() == null ? 0L : client.getBurstCapacity();
                })
                .sum();
    }

    private List<TopClientRow> topClients(List<ApprovedRequest> approvedRequests, List<Client> clients) {
        Map<String, String> namesByClientId = clients.stream()
                .collect(Collectors.toMap(Client::getClientId, Client::getClientName, (left, right) -> left));

        Map<String, List<ApprovedRequest>> byClient = approvedRequests.stream()
                .filter(Objects::nonNull)
                .filter(request -> request.getClientId() != null)
                .collect(Collectors.groupingBy(ApprovedRequest::getClientId));

        Instant dailyCutoff = Instant.now().minus(1, ChronoUnit.DAYS);

        return byClient.entrySet().stream()
                .map(entry -> {
                    String clientId = entry.getKey();
                    List<ApprovedRequest> requests = entry.getValue();
                    long total = requests.size();
                    long daily = requests.stream()
                            .filter(request -> request.getTimestamp() != null)
                            .filter(request -> !request.getTimestamp().isBefore(dailyCutoff))
                            .count();
                    double averageLatency = requests.stream()
                            .map(ApprovedRequest::getLatency)
                            .filter(Objects::nonNull)
                            .mapToLong(Long::longValue)
                            .average()
                            .orElse(0.0d);
                    return new TopClientRow(
                            clientId,
                            namesByClientId.getOrDefault(clientId, clientId),
                            total,
                            daily,
                            averageLatency);
                })
                .sorted(Comparator.comparingLong(TopClientRow::totalRequests)
                        .reversed()
                        .thenComparing(TopClientRow::clientId))
                .limit(TOP_CLIENT_LIMIT)
                .toList();
    }

    private long countSince(List<ApprovedRequest> approvedRequests, Instant cutoff) {
        return approvedRequests.stream()
                .filter(request -> request.getTimestamp() != null)
                .filter(request -> !request.getTimestamp().isBefore(cutoff))
                .count();
    }

    public record DashboardSnapshot(
            long currentUsage,
            long remainingQuota,
            double averageLatencyMillis,
            long dailyUsage,
            long monthlyUsage,
            List<AnalyticsTrendResponse.TrendPoint> trendPoints,
            List<TopClientRow> topClients
    ) {
    }

    public record TopClientRow(
            String clientId,
            String clientName,
            long totalRequests,
            long dailyRequests,
            double averageLatencyMillis
    ) {
    }
}


