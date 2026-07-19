package com.omoluabidotcom.ratelimiterservice.event;

public record ApprovedRequestEvent(
        String clientId,
        String requestId,
        String timestamp,
        long responseTime,
        long remainingTokens
) {
}


