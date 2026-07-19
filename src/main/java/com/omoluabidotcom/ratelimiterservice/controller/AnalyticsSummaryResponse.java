package com.omoluabidotcom.ratelimiterservice.controller;

public record AnalyticsSummaryResponse(
        long totalRequests,
        long allowedRequests,
        long rejectedRequests,
        double averageLatencyMillis,
        long totalDistinctClients,
        long dailyUsage,
        long weeklyUsage,
        long monthlyUsage
) {
}

