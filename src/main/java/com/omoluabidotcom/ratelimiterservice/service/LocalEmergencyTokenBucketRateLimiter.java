package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.Client;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class LocalEmergencyTokenBucketRateLimiter {

    private static final long MILLIS_PER_MINUTE = 60_000L;

    private final Clock clock;
    private final FailSafeRateLimiterProperties properties;
    private final Map<String, EmergencyBucketState> buckets = new ConcurrentHashMap<>();

    LocalEmergencyTokenBucketRateLimiter(Clock clock, FailSafeRateLimiterProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    RateLimitDecision checkRateLimit(Client client) {
        int emergencyBurstCapacity = Math.max(1, Math.min(client.getBurstCapacity(), properties.getEmergencyBurstCapacity()));
        int emergencyRequestsPerMinute = Math.max(1, Math.min(client.getRequestsPerMinute(), properties.getEmergencyRequestsPerMinute()));
        long nowMillis = clock.millis();

        EmergencyBucketState state = buckets.computeIfAbsent(
                client.getClientId(),
                ignored -> new EmergencyBucketState(emergencyBurstCapacity, nowMillis)
        );

        synchronized (state) {
            refillTokens(state, emergencyBurstCapacity, emergencyRequestsPerMinute, nowMillis);
            state.capacity = emergencyBurstCapacity;

            if (state.tokens >= 1.0d) {
                state.tokens -= 1.0d;
                return RateLimitDecision.allowed((long) Math.floor(state.tokens));
            }

            long retryAfterMillis = Math.max(1L,
                    (long) Math.ceil((1.0d - state.tokens) * MILLIS_PER_MINUTE / emergencyRequestsPerMinute));
            return RateLimitDecision.rejected(0L, retryAfterMillis);
        }
    }

    private void refillTokens(
            EmergencyBucketState state,
            int emergencyBurstCapacity,
            int emergencyRequestsPerMinute,
            long nowMillis
    ) {
        if (nowMillis <= state.lastRefillMillis) {
            state.tokens = Math.min(state.tokens, emergencyBurstCapacity);
            return;
        }

        long elapsedMillis = nowMillis - state.lastRefillMillis;
        double refilledTokens = elapsedMillis * (double) emergencyRequestsPerMinute / MILLIS_PER_MINUTE;
        state.tokens = Math.min(emergencyBurstCapacity, state.tokens + refilledTokens);
        state.lastRefillMillis = nowMillis;
    }

    private static final class EmergencyBucketState {

        private double tokens;
        private long lastRefillMillis;
        private int capacity;

        private EmergencyBucketState(int capacity, long nowMillis) {
            this.tokens = capacity;
            this.lastRefillMillis = nowMillis;
            this.capacity = capacity;
        }
    }
}

