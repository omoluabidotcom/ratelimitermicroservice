package com.omoluabidotcom.ratelimiterservice.controller;

import java.util.List;

public record AnalyticsTrendResponse(
        List<TrendPoint> trendPoints
) {
    public record TrendPoint(String day, long totalRequests, long allowedRequests, long rejectedRequests) {
    }
}


