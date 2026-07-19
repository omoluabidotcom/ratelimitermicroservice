package com.omoluabidotcom.ratelimiterservice.service;

import java.time.Clock;
import java.time.Instant;

final class RedisCircuitBreaker {

    private enum State {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private final Clock clock;
    private final int failureThreshold;
    private final java.time.Duration openDuration;

    private State state = State.CLOSED;
    private int consecutiveFailures;
    private Instant openUntil = Instant.EPOCH;

    RedisCircuitBreaker(Clock clock, FailSafeRateLimiterProperties properties) {
        this.clock = clock;
        this.failureThreshold = properties.getCircuitBreakerFailureThreshold();
        this.openDuration = properties.getCircuitBreakerOpenDuration();
    }

    synchronized boolean allowRedisRequest() {
        if (state == State.CLOSED) {
            return true;
        }

        Instant now = clock.instant();
        if (state == State.OPEN && !now.isBefore(openUntil)) {
            state = State.HALF_OPEN;
            return true;
        }

        return false;
    }

    synchronized void recordSuccess() {
        state = State.CLOSED;
        consecutiveFailures = 0;
        openUntil = Instant.EPOCH;
    }

    synchronized void recordFailure() {
        if (state == State.HALF_OPEN) {
            openCircuit();
            return;
        }

        consecutiveFailures++;
        if (consecutiveFailures >= failureThreshold) {
            openCircuit();
        }
    }

    private void openCircuit() {
        state = State.OPEN;
        openUntil = clock.instant().plus(openDuration);
    }
}

