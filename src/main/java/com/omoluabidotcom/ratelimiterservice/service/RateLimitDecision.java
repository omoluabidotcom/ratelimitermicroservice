package com.omoluabidotcom.ratelimiterservice.service;

public record RateLimitDecision(boolean allowed, long remainingTokens, long retryAfterMillis) {

    public static RateLimitDecision allowed(long remainingTokens) {
        return new RateLimitDecision(true, remainingTokens, 0);
    }

    public static RateLimitDecision rejected(long remainingTokens, long retryAfterMillis) {
        return new RateLimitDecision(false, remainingTokens, retryAfterMillis);
    }
}

