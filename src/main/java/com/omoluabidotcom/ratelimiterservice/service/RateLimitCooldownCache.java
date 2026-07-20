package com.omoluabidotcom.ratelimiterservice.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * L1 fast-rejection cache for rate-limited clients.
 *
 * <p>When Redis rejects a request and returns a positive {@code retryAfterMillis},
 * the clientId is entered into a cooldown window for exactly that duration.
 * Every subsequent request arriving within the window is rejected locally,
 * <em>without</em> incurring a Redis round-trip.
 *
 * <p>Accuracy is guaranteed: the cooldown window comes directly from Redis's own
 * {@code retryAfterMillis}, so no request that Redis would approve is ever
 * rejected here.
 *
 * <p>Thread safety: all state is held in a {@link ConcurrentHashMap} and
 * time comparisons use {@link System#nanoTime()}, making all operations
 * lock-free and safe for concurrent use.
 */
@Component
public class RateLimitCooldownCache {

    /** Expiry time in nanoseconds, keyed by clientId. */
    private final ConcurrentHashMap<String, Long> cooldowns = new ConcurrentHashMap<>();

    // ── Read ──────────────────────────────────────────────────────────────────

    /**
     * Returns {@code true} if the client is currently in a rejection cooldown
     * and this request should be rejected immediately without consulting Redis.
     */
    public boolean isInCooldown(String clientId) {
        Long expiryNanos = cooldowns.get(clientId);
        if (expiryNanos == null) {
            return false;
        }
        if (System.nanoTime() >= expiryNanos) {
            // Entry is stale – remove it (best-effort; harmless race on concurrent reads)
            cooldowns.remove(clientId, expiryNanos);
            return false;
        }
        return true;
    }

    // ── Write ─────────────────────────────────────────────────────────────────

    /**
     * Records that the given client was rate-limited by Redis and should be
     * rejected locally for the next {@code retryAfterMillis} milliseconds.
     *
     * <p>Does nothing when {@code retryAfterMillis <= 0}.
     */
    public void recordRejection(String clientId, long retryAfterMillis) {
        if (retryAfterMillis <= 0) {
            return;
        }
        long expiryNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(retryAfterMillis);
        // Overwrite any existing entry – a newer rejection is always more accurate.
        cooldowns.put(clientId, expiryNanos);
    }

    /**
     * Immediately clears the cooldown for a client (e.g., when its quota is
     * increased or its configuration is refreshed).
     */
    public void evict(String clientId) {
        cooldowns.remove(clientId);
    }
}

