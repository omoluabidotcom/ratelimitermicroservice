package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class RedisTokenBucketRateLimiterTest {

    private ClientService clientService;
    private ClientConfigurationCache clientConfigurationCache;
    private MutableClock clock;
    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate redisTemplate;
    private GenericContainer<?> redisContainer;

    @BeforeEach
    void setUp() {
        Assumptions.assumeTrue(DockerClientFactory.instance().isDockerAvailable(), "Docker is not available");

        clientService = Mockito.mock(ClientService.class);
        clientConfigurationCache = new ClientConfigurationCache();
        clock = new MutableClock(Instant.parse("2026-07-18T00:00:00Z"));

        redisContainer = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                .withExposedPorts(6379);
        redisContainer.start();

        connectionFactory = new LettuceConnectionFactory(redisContainer.getHost(), redisContainer.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
    }

    @AfterEach
    void tearDown() {
        if (connectionFactory != null) {
            connectionFactory.getConnection().serverCommands().flushAll();
            connectionFactory.destroy();
        }

        if (redisContainer != null) {
            redisContainer.stop();
        }
    }

    @Test
    void usesRedisToShareBucketStateAcrossServiceInstances() {
        Mockito.when(clientService.findById("shared-client")).thenReturn(client("shared-client", 60, 2));

        RedisTokenBucketRateLimiter firstInstance = new RedisTokenBucketRateLimiter(clientService, redisTemplate, clock, clientConfigurationCache);
        RedisTokenBucketRateLimiter secondInstance = new RedisTokenBucketRateLimiter(clientService, redisTemplate, clock, clientConfigurationCache);

        RateLimitDecision first = firstInstance.checkRateLimit("shared-client");
        RateLimitDecision second = secondInstance.checkRateLimit("shared-client");
        RateLimitDecision third = firstInstance.checkRateLimit("shared-client");

        assertThat(first.allowed()).isTrue();
        assertThat(first.remainingTokens()).isEqualTo(1);
        assertThat(second.allowed()).isTrue();
        assertThat(second.remainingTokens()).isZero();
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfterMillis()).isEqualTo(1_000);
    }

    @Test
    void consumesTokensAtomicallyUnderConcurrentRequests() throws Exception {
        Mockito.when(clientService.findById("concurrent-client")).thenReturn(client("concurrent-client", 60, 10));
        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(clientService, redisTemplate, clock, clientConfigurationCache);

        int totalRequests = 20;
        CountDownLatch ready = new CountDownLatch(totalRequests);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<RateLimitDecision>> futures = new ArrayList<>();

        ExecutorService executorService = Executors.newFixedThreadPool(totalRequests);
        try {
            for (int i = 0; i < totalRequests; i++) {
                futures.add(executorService.submit(() -> {
                    ready.countDown();
                    assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                    return rateLimiter.checkRateLimit("concurrent-client");
                }));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<RateLimitDecision> decisions = new ArrayList<>();
            for (Future<RateLimitDecision> future : futures) {
                decisions.add(future.get(5, TimeUnit.SECONDS));
            }

            long allowedCount = decisions.stream().filter(RateLimitDecision::allowed).count();
            long rejectedCount = decisions.stream().filter(decision -> !decision.allowed()).count();

            assertThat(allowedCount).isEqualTo(10);
            assertThat(rejectedCount).isEqualTo(10);
            assertThat(decisions.stream()
                    .filter(decision -> !decision.allowed())
                    .allMatch(decision -> decision.retryAfterMillis() == 1_000)).isTrue();
        } finally {
            executorService.shutdown();
        }
    }

    @Test
    void handlesOneThousandConcurrentRequestsWithoutDuplicateApprovalsOrLostUpdates() throws Exception {
        int burstCapacity = 400;
        int requestsPerMinute = 60;
        int totalRequests = 1_000;

        Mockito.when(clientService.findById("high-concurrency-client"))
                .thenReturn(client("high-concurrency-client", requestsPerMinute, burstCapacity));

        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(clientService, redisTemplate, clock, clientConfigurationCache);

        CountDownLatch ready = new CountDownLatch(totalRequests);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(totalRequests);
        List<Future<RateLimitDecision>> futures = new ArrayList<>();

        ExecutorService executorService = Executors.newFixedThreadPool(64);
        try {
            for (int i = 0; i < totalRequests; i++) {
                futures.add(executorService.submit(() -> {
                    ready.countDown();
                    assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                    try {
                        return rateLimiter.checkRateLimit("high-concurrency-client");
                    } finally {
                        done.countDown();
                    }
                }));
            }

            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            await().atMost(20, TimeUnit.SECONDS).until(() -> done.getCount() == 0);

            List<RateLimitDecision> decisions = new ArrayList<>(totalRequests);
            for (Future<RateLimitDecision> future : futures) {
                decisions.add(future.get(15, TimeUnit.SECONDS));
            }

            long allowedCount = decisions.stream().filter(RateLimitDecision::allowed).count();
            long rejectedCount = decisions.stream().filter(decision -> !decision.allowed()).count();

            assertThat(allowedCount).isEqualTo(burstCapacity);
            assertThat(rejectedCount).isEqualTo(totalRequests - burstCapacity);

            Set<Long> remainingValuesForAllowed = decisions.stream()
                    .filter(RateLimitDecision::allowed)
                    .map(RateLimitDecision::remainingTokens)
                    .collect(java.util.stream.Collectors.toSet());

            // Remaining token values must be exactly [0..burstCapacity-1] when each approval is unique.
            assertThat(remainingValuesForAllowed).hasSize(burstCapacity);
            assertThat(remainingValuesForAllowed).contains(0L, (long) burstCapacity - 1L);

            RateLimitDecision afterBurst = rateLimiter.checkRateLimit("high-concurrency-client");
            assertThat(afterBurst.allowed()).isFalse();
            assertThat(afterBurst.remainingTokens()).isZero();
            assertThat(afterBurst.retryAfterMillis()).isGreaterThan(0);
        } finally {
            executorService.shutdown();
        }
    }

    @Test
    void refillsTokensUsingRedisStateAndClockProgress() {
        Mockito.when(clientService.findById("refill-client")).thenReturn(client("refill-client", 60, 2));
        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(clientService, redisTemplate, clock, clientConfigurationCache);

        assertThat(rateLimiter.checkRateLimit("refill-client").allowed()).isTrue();
        assertThat(rateLimiter.checkRateLimit("refill-client").allowed()).isTrue();

        RateLimitDecision exhausted = rateLimiter.checkRateLimit("refill-client");
        assertThat(exhausted.allowed()).isFalse();
        assertThat(exhausted.retryAfterMillis()).isEqualTo(1_000);

        clock.advance(Duration.ofSeconds(1));

        RateLimitDecision afterRefill = rateLimiter.checkRateLimit("refill-client");
        assertThat(afterRefill.allowed()).isTrue();
        assertThat(afterRefill.remainingTokens()).isZero();
    }

    @Test
    void appliesUpdatedQuotaConfigurationAcrossRedisBackedChecks() {
        Client original = client("updated-client", 60, 2);
        Client updated = client("updated-client", 120, 4);
        Mockito.when(clientService.findById("updated-client")).thenReturn(original);
        RedisTokenBucketRateLimiter rateLimiter = new RedisTokenBucketRateLimiter(clientService, redisTemplate, clock, clientConfigurationCache);

        assertThat(rateLimiter.checkRateLimit("updated-client").allowed()).isTrue();
        assertThat(rateLimiter.checkRateLimit("updated-client").allowed()).isTrue();
        assertThat(rateLimiter.checkRateLimit("updated-client").allowed()).isFalse();

        clock.advance(Duration.ofSeconds(1));
        clientConfigurationCache.put(updated);

        RateLimitDecision afterQuotaUpdate = rateLimiter.checkRateLimit("updated-client");
        RateLimitDecision extraCapacity = rateLimiter.checkRateLimit("updated-client");

        assertThat(afterQuotaUpdate.allowed()).isTrue();
        assertThat(afterQuotaUpdate.remainingTokens()).isEqualTo(1);
        assertThat(extraCapacity.allowed()).isTrue();
        assertThat(extraCapacity.remainingTokens()).isZero();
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



