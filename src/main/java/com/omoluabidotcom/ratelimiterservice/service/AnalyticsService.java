package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.ApprovedRequest;
import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsClientResponse;
import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsSummaryResponse;
import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsTrendResponse;
import com.omoluabidotcom.ratelimiterservice.repository.ApprovedRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private final ApprovedRequestRepository approvedRequestRepository;

    public AnalyticsService(ApprovedRequestRepository approvedRequestRepository) {
        this.approvedRequestRepository = approvedRequestRepository;
    }

    public AnalyticsClientResponse getClientAnalytics(String clientId) {
        List<ApprovedRequest> requests = approvedRequestRepository.findByClientId(clientId);
        long total = requests.size();
        long allowed = total;
        long rejected = 0L;
        double averageLatency = averageLatency(requests);
        long dailyUsage = countSince(requests, startOfUtcDay(LocalDate.now(ZoneOffset.UTC)));
        long weeklyUsage = countSince(requests, startOfUtcDay(LocalDate.now(ZoneOffset.UTC).minusDays(7)));
        long monthlyUsage = countSince(requests, startOfUtcDay(LocalDate.now(ZoneOffset.UTC).minusDays(30)));

        return new AnalyticsClientResponse(clientId, total, allowed, rejected, averageLatency, 0L, dailyUsage, weeklyUsage, monthlyUsage);
    }

    public AnalyticsTrendResponse getTrends() {
        Map<LocalDate, List<ApprovedRequest>> groupedByDay = approvedRequestRepository.findAll().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(
                        request -> request.getTimestamp().atZone(ZoneOffset.UTC).toLocalDate(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        List<AnalyticsTrendResponse.TrendPoint> points = groupedByDay.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    List<ApprovedRequest> requests = entry.getValue();
                    long total = requests.size();
                    return new AnalyticsTrendResponse.TrendPoint(
                            entry.getKey().toString(),
                            total,
                            total,
                            0L);
                })
                .toList();

        return new AnalyticsTrendResponse(points);
    }

    public AnalyticsSummaryResponse getSummary() {
        List<ApprovedRequest> requests = approvedRequestRepository.findAll();
        long total = requests.size();
        long allowed = total;
        long rejected = 0L;
        double averageLatency = averageLatency(requests);
        long distinctClients = requests.stream()
                .map(ApprovedRequest::getClientId)
                .filter(Objects::nonNull)
                .distinct()
                .count();
        long dailyUsage = countSince(requests, startOfUtcDay(LocalDate.now(ZoneOffset.UTC)));
        long weeklyUsage = countSince(requests, startOfUtcDay(LocalDate.now(ZoneOffset.UTC).minusDays(7)));
        long monthlyUsage = countSince(requests, startOfUtcDay(LocalDate.now(ZoneOffset.UTC).minusDays(30)));

        return new AnalyticsSummaryResponse(total, allowed, rejected, averageLatency, distinctClients, dailyUsage, weeklyUsage, monthlyUsage);
    }

    private double averageLatency(List<ApprovedRequest> requests) {
        return requests.stream()
                .map(ApprovedRequest::getLatency)
                .filter(Objects::nonNull)
                .mapToLong(Long::longValue)
                .average()
                .orElse(0.0d);
    }

    private long countSince(List<ApprovedRequest> requests, Instant cutoff) {
        return requests.stream()
                .filter(request -> request.getTimestamp() != null)
                .filter(request -> !request.getTimestamp().isBefore(cutoff))
                .count();
    }

    private Instant startOfUtcDay(LocalDate day) {
        return day.atStartOfDay(ZoneId.of("UTC")).toInstant();
    }
}



