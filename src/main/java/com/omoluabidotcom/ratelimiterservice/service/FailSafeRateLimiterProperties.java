package com.omoluabidotcom.ratelimiterservice.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;

@Component
@Validated
@ConfigurationProperties(prefix = "app.rate-limit.fail-safe")
public class FailSafeRateLimiterProperties {

    private boolean enabled = true;

    @Min(1)
    private int emergencyRequestsPerMinute = 10;

    @Min(1)
    private int emergencyBurstCapacity = 5;

    @Min(1)
    private int circuitBreakerFailureThreshold = 3;

    @NotNull
    private Duration circuitBreakerOpenDuration = Duration.ofSeconds(10);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getEmergencyRequestsPerMinute() {
        return emergencyRequestsPerMinute;
    }

    public void setEmergencyRequestsPerMinute(int emergencyRequestsPerMinute) {
        this.emergencyRequestsPerMinute = emergencyRequestsPerMinute;
    }

    public int getEmergencyBurstCapacity() {
        return emergencyBurstCapacity;
    }

    public void setEmergencyBurstCapacity(int emergencyBurstCapacity) {
        this.emergencyBurstCapacity = emergencyBurstCapacity;
    }

    public int getCircuitBreakerFailureThreshold() {
        return circuitBreakerFailureThreshold;
    }

    public void setCircuitBreakerFailureThreshold(int circuitBreakerFailureThreshold) {
        this.circuitBreakerFailureThreshold = circuitBreakerFailureThreshold;
    }

    public Duration getCircuitBreakerOpenDuration() {
        return circuitBreakerOpenDuration;
    }

    public void setCircuitBreakerOpenDuration(Duration circuitBreakerOpenDuration) {
        this.circuitBreakerOpenDuration = circuitBreakerOpenDuration;
    }
}

