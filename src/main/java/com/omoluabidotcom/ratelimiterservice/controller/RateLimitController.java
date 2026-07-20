package com.omoluabidotcom.ratelimiterservice.controller;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import com.omoluabidotcom.ratelimiterservice.metrics.RateLimitMetrics;
import com.omoluabidotcom.ratelimiterservice.service.RateLimitDecision;
import com.omoluabidotcom.ratelimiterservice.service.RateLimitEventPublisher;
import com.omoluabidotcom.ratelimiterservice.service.RedisTokenBucketRateLimiter;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/rate-limit")
public class RateLimitController {

    private final RedisTokenBucketRateLimiter rateLimiter;
    private final RateLimitEventPublisher eventPublisher;
    private final RateLimitMetrics metrics;

    public RateLimitController(
            RedisTokenBucketRateLimiter rateLimiter,
            RateLimitEventPublisher eventPublisher,
            RateLimitMetrics metrics) {
        this.rateLimiter = rateLimiter;
        this.eventPublisher = eventPublisher;
        this.metrics = metrics;
    }

    @PostMapping("/check")
    public RateLimitCheckResponse check(@Valid @RequestBody RateLimitCheckRequest request) {
        long startNanos = System.nanoTime();

        RateLimitDecision decision = rateLimiter.checkRateLimit(request.clientId());

        long elapsedNanos = System.nanoTime() - startNanos;
        long responseTimeMillis = elapsedNanos / 1_000_000;
        metrics.getRequestLatencyTimer().record(elapsedNanos, TimeUnit.NANOSECONDS);

        if (decision.allowed()) {
            metrics.recordAllowed();
            eventPublisher.publishApprovedRequest(new ApprovedRequestEvent(
                    request.clientId(),
                    request.requestId(),
                    request.timestamp().toString(),
                    responseTimeMillis,
                    decision.remainingTokens()
            ));
        } else {
            metrics.recordRejected();
        }

        return new RateLimitCheckResponse(decision.allowed(), decision.remainingTokens(), decision.retryAfterMillis());
    }
}

