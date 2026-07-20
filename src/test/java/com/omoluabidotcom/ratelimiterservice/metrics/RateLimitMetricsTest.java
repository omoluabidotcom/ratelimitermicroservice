package com.omoluabidotcom.ratelimiterservice.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitMetricsTest {

    private SimpleMeterRegistry registry;
    private RateLimitMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new RateLimitMetrics(registry);
    }

    // ── Counter tests ────────────────────────────────────────────────────────

    @Test
    void recordAllowed_incrementsAllowedCounter() {
        metrics.recordAllowed();
        metrics.recordAllowed();

        Counter counter = registry.find("rate_limit_requests_total").tag("result", "allowed").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(2.0);
    }

    @Test
    void recordRejected_incrementsRejectedCounter() {
        metrics.recordRejected();

        Counter counter = registry.find("rate_limit_requests_total").tag("result", "rejected").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }

    @Test
    void allowedAndRejectedCountersAreIndependent() {
        metrics.recordAllowed();
        metrics.recordAllowed();
        metrics.recordAllowed();
        metrics.recordRejected();

        double allowed = registry.find("rate_limit_requests_total").tag("result", "allowed").counter().count();
        double rejected = registry.find("rate_limit_requests_total").tag("result", "rejected").counter().count();

        assertThat(allowed).isEqualTo(3.0);
        assertThat(rejected).isEqualTo(1.0);
    }

    @Test
    void recordRedisFailure_incrementsRedisFailureCounter() {
        metrics.recordRedisFailure();
        metrics.recordRedisFailure();

        Counter counter = registry.find("rate_limit_redis_failures_total").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(2.0);
    }

    @Test
    void recordKafkaFailure_incrementsKafkaFailureCounter() {
        metrics.recordKafkaFailure();

        Counter counter = registry.find("rate_limit_kafka_failures_total").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }

    @Test
    void initialCountersAreZero() {
        assertThat(registry.find("rate_limit_requests_total").tag("result", "allowed").counter().count()).isZero();
        assertThat(registry.find("rate_limit_requests_total").tag("result", "rejected").counter().count()).isZero();
        assertThat(registry.find("rate_limit_redis_failures_total").counter().count()).isZero();
        assertThat(registry.find("rate_limit_kafka_failures_total").counter().count()).isZero();
    }

    // ── Timer tests ──────────────────────────────────────────────────────────

    @Test
    void requestLatencyTimer_recordsMeasurements() {
        Timer timer = metrics.getRequestLatencyTimer();
        timer.record(5, TimeUnit.MILLISECONDS);
        timer.record(10, TimeUnit.MILLISECONDS);

        assertThat(timer.count()).isEqualTo(2);
        assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(15.0);
    }

    @Test
    void redisLatencyTimer_recordsMeasurements() {
        Timer timer = metrics.getRedisLatencyTimer();
        timer.record(2, TimeUnit.MILLISECONDS);

        assertThat(timer.count()).isEqualTo(1);
        assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(2.0);
    }

    @Test
    void kafkaPublishTimer_recordsMeasurements() {
        Timer timer = metrics.getKafkaPublishTimer();
        timer.record(20, TimeUnit.MILLISECONDS);
        timer.record(30, TimeUnit.MILLISECONDS);

        assertThat(timer.count()).isEqualTo(2);
        assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(50.0);
    }

    @Test
    void timersAreRegisteredWithCorrectNames() {
        assertThat(registry.find("rate_limit_request_duration_seconds").timer()).isNotNull();
        assertThat(registry.find("rate_limit_redis_duration_seconds").timer()).isNotNull();
        assertThat(registry.find("rate_limit_kafka_publish_duration_seconds").timer()).isNotNull();
    }

    @Test
    void timerSampleStopsAndRecordsOnKafkaPublishTimer() {
        io.micrometer.core.instrument.Timer.Sample sample = io.micrometer.core.instrument.Timer.start();
        // simulate some work
        sample.stop(metrics.getKafkaPublishTimer());

        assertThat(metrics.getKafkaPublishTimer().count()).isEqualTo(1);
    }
}

