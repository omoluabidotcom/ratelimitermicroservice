package com.omoluabidotcom.ratelimiterservice.controller;

public record RateLimitCheckResponse(boolean allowed, long remainingTokens, long retryAfter) {
}

