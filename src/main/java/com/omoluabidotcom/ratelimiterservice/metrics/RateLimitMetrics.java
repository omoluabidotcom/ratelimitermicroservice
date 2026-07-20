package com.omoluabidotcom.ratelimiterservice.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

/**
 * Central Micrometer metrics for the rate limiter service.
 *
 * <p>Tracks:
 * <ul>
 *   <li>Request latency (end-to-end)
 *   <li>Redis Lua script latency
 *   <li>Kafka publish duration
 *   <li>Allowed / rejected request counters
 *   <li>Redis failure counter
 *   <li>Kafka failure counter
 * </ul>
 */
@Component
public class RateLimitMetrics {

    // ── Counters ─────────────────────────────────────────────────────────────

    private final Counter allowedRequestsCounter;
    private final Counter rejectedRequestsCounter;
    private final Counter redisFailuresCounter;
    private final Counter kafkaFailuresCounter;

    // ── Timers ────────────────────────────────────────────────────────────────

    private final Timer requestLatencyTimer;
    private final Timer redisLatencyTimer;
    private final Timer kafkaPublishTimer;

    public RateLimitMetrics(MeterRegistry registry) {
        this.allowedRequestsCounter = Counter.builder("rate_limit_requests_total")
                .tag("result", "allowed")
                .description("Total number of rate-limit requests that were allowed")
                .register(registry);

        this.rejectedRequestsCounter = Counter.builder("rate_limit_requests_total")
                .tag("result", "rejected")
                .description("Total number of rate-limit requests that were rejected")
                .register(registry);

        this.redisFailuresCounter = Counter.builder("rate_limit_redis_failures_total")
                .description("Total number of Redis failures encountered during rate-limit checks")
                .register(registry);

        this.kafkaFailuresCounter = Counter.builder("rate_limit_kafka_failures_total")
                .description("Total number of Kafka publish failures for approved-request events")
                .register(registry);

        this.requestLatencyTimer = Timer.builder("rate_limit_request_duration_seconds")
                .description("End-to-end latency of rate-limit check requests")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);

        this.redisLatencyTimer = Timer.builder("rate_limit_redis_duration_seconds")
                .description("Latency of the Redis token-bucket Lua script execution")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);

        this.kafkaPublishTimer = Timer.builder("rate_limit_kafka_publish_duration_seconds")
                .description("Duration of Kafka publish operations for approved-request events")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
    }

    // ── Counter helpers ───────────────────────────────────────────────────────

    public void recordAllowed() {
        allowedRequestsCounter.increment();
    }

    public void recordRejected() {
        rejectedRequestsCounter.increment();
    }

    public void recordRedisFailure() {
        redisFailuresCounter.increment();
    }

    public void recordKafkaFailure() {
        kafkaFailuresCounter.increment();
    }

    // ── Timer accessors ───────────────────────────────────────────────────────

    public Timer getRequestLatencyTimer() {
        return requestLatencyTimer;
    }

    public Timer getRedisLatencyTimer() {
        return redisLatencyTimer;
    }

    public Timer getKafkaPublishTimer() {
        return kafkaPublishTimer;
    }
}

