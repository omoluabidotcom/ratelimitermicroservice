package com.omoluabidotcom.ratelimiterservice.exception;

public record ApiValidationError(String field, String message, String rejectedValue) {
}

