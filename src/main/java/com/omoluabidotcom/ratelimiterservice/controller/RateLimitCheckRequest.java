package com.omoluabidotcom.ratelimiterservice.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record RateLimitCheckRequest(
        @NotBlank String clientId,
        @NotBlank String requestId,
        @NotNull Instant timestamp
) {
}

