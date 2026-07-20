package com.omoluabidotcom.ratelimiterservice.service;

import com.omoluabidotcom.ratelimiterservice.domain.Client;
import com.omoluabidotcom.ratelimiterservice.exception.ClientDisabledException;
import com.omoluabidotcom.ratelimiterservice.metrics.RateLimitMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class RedisTokenBucketRateLimiter {

    private static final long MILLIS_PER_MINUTE = 60_000L;
    private static final String KEY_PREFIX = "rate-limit:bucket:";
    private static final Logger LOG = LoggerFactory.getLogger(RedisTokenBucketRateLimiter.class);

    private final ClientService clientService;
    private final StringRedisTemplate redisTemplate;
    private final Clock clock;
    private final DefaultRedisScript<List> consumeTokenScript;
    private final ClientConfigurationCache clientConfigurationCache;
    private final FailSafeRateLimiterProperties failSafeProperties;
    private final RedisCircuitBreaker redisCircuitBreaker;
    private final LocalEmergencyTokenBucketRateLimiter localEmergencyTokenBucketRateLimiter;
    private final RateLimitMetrics metrics;
    private final RateLimitCooldownCache cooldownCache;

    // ── Primary Spring constructor ─────────────────────────────────────────────

    @Autowired
    public RedisTokenBucketRateLimiter(
            ClientService clientService,
            StringRedisTemplate redisTemplate,
            ClientConfigurationCache clientConfigurationCache,
            FailSafeRateLimiterProperties failSafeProperties,
            RateLimitMetrics metrics,
            RateLimitCooldownCache cooldownCache) {
        this(clientService, redisTemplate, Clock.systemUTC(), clientConfigurationCache,
                failSafeProperties, metrics, cooldownCache);
    }

    // ── Test constructors (package-private) ───────────────────────────────────

    RedisTokenBucketRateLimiter(
            ClientService clientService,
            StringRedisTemplate redisTemplate,
            Clock clock,
            ClientConfigurationCache clientConfigurationCache) {
        this(clientService, redisTemplate, clock, clientConfigurationCache,
                new FailSafeRateLimiterProperties(),
                new RateLimitMetrics(new SimpleMeterRegistry()),
                new RateLimitCooldownCache());
    }

    RedisTokenBucketRateLimiter(
            ClientService clientService,
            StringRedisTemplate redisTemplate,
            Clock clock,
            ClientConfigurationCache clientConfigurationCache,
            FailSafeRateLimiterProperties failSafeProperties) {
        this(clientService, redisTemplate, clock, clientConfigurationCache, failSafeProperties,
                new RateLimitMetrics(new SimpleMeterRegistry()),
                new RateLimitCooldownCache());
    }

    // ── Full-parameter base constructor ───────────────────────────────────────

    RedisTokenBucketRateLimiter(
            ClientService clientService,
            StringRedisTemplate redisTemplate,
            Clock clock,
            ClientConfigurationCache clientConfigurationCache,
            FailSafeRateLimiterProperties failSafeProperties,
            RateLimitMetrics metrics,
            RateLimitCooldownCache cooldownCache) {
        this.clientService = clientService;
        this.redisTemplate = redisTemplate;
        this.clock = clock;
        this.clientConfigurationCache = clientConfigurationCache;
        this.failSafeProperties = failSafeProperties;
        this.metrics = metrics;
        this.cooldownCache = cooldownCache;
        this.redisCircuitBreaker = new RedisCircuitBreaker(clock, failSafeProperties);
        this.localEmergencyTokenBucketRateLimiter = new LocalEmergencyTokenBucketRateLimiter(clock, failSafeProperties);
        this.consumeTokenScript = new DefaultRedisScript<>();
        this.consumeTokenScript.setLocation(new ClassPathResource("redis/token_bucket.lua"));
        this.consumeTokenScript.setResultType(List.class);
    }

    // ── Public API ────────────────────────────────────────────────────────────

    public RateLimitDecision checkRateLimit(String clientId) {
        Client client = clientConfigurationCache.get(clientId, clientService::findById);
        if (!Boolean.TRUE.equals(client.getEnabled())) {
            throw new ClientDisabledException(clientId);
        }

        if (!failSafeProperties.isEnabled()) {
            return checkWithCooldown(clientId, client);
        }

        if (!redisCircuitBreaker.allowRedisRequest()) {
            return localEmergencyTokenBucketRateLimiter.checkRateLimit(client);
        }

        try {
            RateLimitDecision decision = checkWithCooldown(clientId, client);
            redisCircuitBreaker.recordSuccess();
            return decision;
        } catch (RuntimeException ex) {
            redisCircuitBreaker.recordFailure();
            LOG.warn("Redis unavailable for clientId={}, falling back to emergency local bucket: {}", clientId, ex.getMessage());
            LOG.debug("Redis failure details for clientId={}", clientId, ex);
            return localEmergencyTokenBucketRateLimiter.checkRateLimit(client);
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Fast-path: if this client is still in its rejection cooldown window, return
     * a cached rejected decision without a Redis round-trip.  Otherwise delegate
     * to Redis and update the cooldown on a new rejection.
     */
    private RateLimitDecision checkWithCooldown(String clientId, Client client) {
        // L1 fast rejection: skip Redis while client is rate-limited
        if (cooldownCache.isInCooldown(clientId)) {
            return RateLimitDecision.rejected(0, 0);
        }

        RateLimitDecision decision = checkRateLimitWithRedis(clientId, client);

        // Cache the rejection window so subsequent requests skip Redis
        if (!decision.allowed()) {
            cooldownCache.recordRejection(clientId, decision.retryAfterMillis());
        }

        return decision;
    }

    private RateLimitDecision checkRateLimitWithRedis(String clientId, Client client) {
        Instant now = clock.instant();
        long ttlMillis = calculateTtlMillis(client);

        List<?> result;
        try {
            result = redisTemplate.execute(
                    consumeTokenScript,
                    List.of(KEY_PREFIX + clientId),
                    String.valueOf(client.getBurstCapacity()),
                    String.valueOf(client.getRequestsPerMinute()),
                    String.valueOf(now.toEpochMilli()),
                    String.valueOf(ttlMillis)
            );
        } catch (RuntimeException ex) {
            metrics.recordRedisFailure();
            throw ex;
        }

        if (result == null || result.size() != 3) {
            throw new IllegalStateException("Redis token bucket script returned an invalid result");
        }

        boolean allowed = toLong(result.get(0)) == 1L;
        long remainingTokens = toLong(result.get(1));
        long retryAfterMillis = toLong(result.get(2));

        return allowed
                ? RateLimitDecision.allowed(remainingTokens)
                : RateLimitDecision.rejected(remainingTokens, retryAfterMillis);
    }

    private long calculateTtlMillis(Client client) {
        long millisToRefillFromEmpty = (long) Math.ceil(client.getBurstCapacity() * (double) MILLIS_PER_MINUTE / client.getRequestsPerMinute());
        return Math.max(MILLIS_PER_MINUTE, millisToRefillFromEmpty * 2);
    }

    private long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }
}
