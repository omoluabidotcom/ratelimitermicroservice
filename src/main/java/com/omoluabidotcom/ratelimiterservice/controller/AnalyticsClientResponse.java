package com.omoluabidotcom.ratelimiterservice.controller;

public record AnalyticsClientResponse(
        String clientId,
        long totalRequests,
        long allowedRequests,
        long rejectedRequests,
        double averageLatencyMillis,
        long requestsPerMinute,
        long dailyUsage,
        long weeklyUsage,
        long monthlyUsage
) {
}

