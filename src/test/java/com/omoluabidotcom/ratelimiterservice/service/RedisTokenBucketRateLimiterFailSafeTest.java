package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisTokenBucketRateLimiterFailSafeTest {

    private ClientService clientService;
    private StringRedisTemplate redisTemplate;
    private ClientConfigurationCache clientConfigurationCache;
    private MutableClock clock;
    private FailSafeRateLimiterProperties failSafeRateLimiterProperties;

    @BeforeEach
    void setUp() {
        clientService = Mockito.mock(ClientService.class);
        redisTemplate = Mockito.mock(StringRedisTemplate.class);
        clientConfigurationCache = new ClientConfigurationCache();
        clock = new MutableClock(Instant.parse("2026-07-19T00:00:00Z"));
        failSafeRateLimiterProperties = new FailSafeRateLimiterProperties();
        failSafeRateLimiterProperties.setEmergencyBurstCapacity(2);
        failSafeRateLimiterProperties.setEmergencyRequestsPerMinute(60);
        failSafeRateLimiterProperties.setCircuitBreakerFailureThreshold(2);
        failSafeRateLimiterProperties.setCircuitBreakerOpenDuration(Duration.ofSeconds(5));
    }

    @Test
    void fallsBackToEmergencyBucketWhenRedisIsUnavailable() {
        when(clientService.findById("redis-down-client")).thenReturn(client("redis-down-client", 120, 4));
        when(redisTemplate.execute(any(), anyList(), any(), any(), any(), any()))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"));

        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(
                clientService,
                redisTemplate,
                clock,
                clientConfigurationCache,
                failSafeRateLimiterProperties
        );

        RateLimitDecision first = rateLimiter.checkRateLimit("redis-down-client");
        RateLimitDecision second = rateLimiter.checkRateLimit("redis-down-client");
        RateLimitDecision third = rateLimiter.checkRateLimit("redis-down-client");

        assertThat(first.allowed()).isTrue();
        assertThat(first.remainingTokens()).isEqualTo(1);
        assertThat(second.allowed()).isTrue();
        assertThat(second.remainingTokens()).isZero();
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfterMillis()).isGreaterThan(0);
    }

    @Test
    void recoversAfterRedisBecomesAvailableAgain() {
        when(clientService.findById("recovery-client")).thenReturn(client("recovery-client", 120, 4));
        when(redisTemplate.execute(any(), anyList(), any(), any(), any(), any()))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"))
                .thenReturn(List.of(1L, 3L, 0L));

        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(
                clientService,
                redisTemplate,
                clock,
                clientConfigurationCache,
                failSafeRateLimiterProperties
        );

        assertThat(rateLimiter.checkRateLimit("recovery-client").allowed()).isTrue();
        assertThat(rateLimiter.checkRateLimit("recovery-client").allowed()).isTrue();
        assertThat(rateLimiter.checkRateLimit("recovery-client").allowed()).isFalse();
        verify(redisTemplate, times(2)).execute(any(), anyList(), any(), any(), any(), any());

        clock.advance(Duration.ofSeconds(5));

        RateLimitDecision recovered = rateLimiter.checkRateLimit("recovery-client");

        assertThat(recovered.allowed()).isTrue();
        assertThat(recovered.remainingTokens()).isEqualTo(3);
        verify(redisTemplate, times(3)).execute(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void continuesUsingRedisAfterSingleTransientFailure() {
        when(clientService.findById("partial-outage-client")).thenReturn(client("partial-outage-client", 120, 4));
        when(redisTemplate.execute(any(), anyList(), any(), any(), any(), any()))
                .thenThrow(new RedisConnectionFailureException("Temporary Redis blip"))
                .thenReturn(List.of(1L, 2L, 0L));

        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(
                clientService,
                redisTemplate,
                clock,
                clientConfigurationCache,
                failSafeRateLimiterProperties
        );

        RateLimitDecision fallbackDecision = rateLimiter.checkRateLimit("partial-outage-client");
        RateLimitDecision recoveredDecision = rateLimiter.checkRateLimit("partial-outage-client");

        assertThat(fallbackDecision.allowed()).isTrue();
        assertThat(recoveredDecision.allowed()).isTrue();
        assertThat(recoveredDecision.remainingTokens()).isEqualTo(2);
        verify(redisTemplate, times(2)).execute(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void opensCircuitBreakerAfterConsecutiveRedisFailures() {
        when(clientService.findById("circuit-breaker-client")).thenReturn(client("circuit-breaker-client", 120, 4));
        when(redisTemplate.execute(any(), anyList(), any(), any(), any(), any()))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"));

        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(
                clientService,
                redisTemplate,
                clock,
                clientConfigurationCache,
                failSafeRateLimiterProperties
        );

        assertThat(rateLimiter.checkRateLimit("circuit-breaker-client").allowed()).isTrue();
        assertThat(rateLimiter.checkRateLimit("circuit-breaker-client").allowed()).isTrue();
        RateLimitDecision duringOpenCircuit = rateLimiter.checkRateLimit("circuit-breaker-client");

        assertThat(duringOpenCircuit.allowed()).isFalse();
        verify(redisTemplate, times(2)).execute(any(), anyList(), any(), any(), any(), any());
    }

    private static Client client(String clientId, int requestsPerMinute, int burstCapacity) {
        Client client = new Client();
        client.setClientId(clientId);
        client.setClientName("Client " + clientId);
        client.setRequestsPerMinute(requestsPerMinute);
        client.setBurstCapacity(burstCapacity);
        client.setEnabled(Boolean.TRUE);
        return client;
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }
    }
}

