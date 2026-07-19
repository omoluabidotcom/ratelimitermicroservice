package com.omoluabidotcom.ratelimiterservice.controller;

import com.omoluabidotcom.ratelimiterservice.event.ApprovedRequestEvent;
import com.omoluabidotcom.ratelimiterservice.service.RateLimitDecision;
import com.omoluabidotcom.ratelimiterservice.service.RateLimitEventPublisher;
import com.omoluabidotcom.ratelimiterservice.service.RedisTokenBucketRateLimiter;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/rate-limit")
public class RateLimitController {

    private final RedisTokenBucketRateLimiter rateLimiter;
    private final RateLimitEventPublisher eventPublisher;

    public RateLimitController(RedisTokenBucketRateLimiter rateLimiter, RateLimitEventPublisher eventPublisher) {
        this.rateLimiter = rateLimiter;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/check")
    public RateLimitCheckResponse check(@Valid @RequestBody RateLimitCheckRequest request) {
        long startNanos = System.nanoTime();
        RateLimitDecision decision = rateLimiter.checkRateLimit(request.clientId());
        long responseTimeMillis = (System.nanoTime() - startNanos) / 1_000_000;

        if (decision.allowed()) {
            System.out.println("Approved requestttttttttttttttttttttttttttttttttttttttt: " + request + " in " + responseTimeMillis + "ms");
            eventPublisher.publishApprovedRequest(new ApprovedRequestEvent(
                    request.clientId(),
                    request.requestId(),
                    request.timestamp().toString(),
                    responseTimeMillis,
                    decision.remainingTokens()
            ));
        }

        return new RateLimitCheckResponse(decision.allowed(), decision.remainingTokens(), decision.retryAfterMillis());
    }
}

