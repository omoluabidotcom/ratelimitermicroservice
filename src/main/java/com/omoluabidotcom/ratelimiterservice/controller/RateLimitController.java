package com.omoluabidotcom.ratelimiterservice.controller;

import com.omoluabidotcom.ratelimiterservice.service.RateLimitDecision;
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

    public RateLimitController(RedisTokenBucketRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/check")
    public RateLimitCheckResponse check(@Valid @RequestBody RateLimitCheckRequest request) {
        RateLimitDecision decision = rateLimiter.checkRateLimit(request.clientId());
        return new RateLimitCheckResponse(decision.allowed(), decision.remainingTokens(), decision.retryAfterMillis());
    }
}

