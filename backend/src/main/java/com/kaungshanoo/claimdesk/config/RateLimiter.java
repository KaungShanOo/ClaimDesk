package com.kaungshanoo.claimdesk.config;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits how many requests each key (a user) can make, with a token bucket per key held in memory.
 *
 * <p>Each bucket holds up to {@code perMinute} tokens and refills steadily at {@code perMinute} tokens a minute.
 * A request spends one token, so a user can make a short burst of up to {@code perMinute} requests, then one more
 * each time a token refills. In memory is enough for one server; with several instances behind a load balancer the
 * buckets would need to move to a shared store such as Redis.
 */
public class RateLimiter {

    // Forget users whose bucket is full again once this many are tracked, so memory stays bounded
    private static final int CLEANUP_ABOVE = 10_000;

    private final int capacity;
    private final double tokensPerMilli;
    private final Clock clock;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimiter(int perMinute, Clock clock) {
        if (perMinute <= 0) {
            throw new IllegalArgumentException("perMinute must be positive");
        }
        this.capacity = perMinute;
        this.tokensPerMilli = perMinute / 60_000.0;
        this.clock = clock;
    }

    /**
     * Spends a token for {@code key} if one is left.
     *
     * @return 0 if the request may go ahead, otherwise how many whole seconds to wait before trying again
     */
    public long tryAcquire(String key) {
        long now = clock.millis();
        if (buckets.size() > CLEANUP_ABOVE) {
            buckets.values().removeIf(bucket -> bucket.isFull(now));
        }
        return buckets.computeIfAbsent(key, k -> new Bucket(now)).tryTake(now);
    }

    private final class Bucket {
        private double tokens = capacity;
        private long updatedAt;

        Bucket(long now) {
            updatedAt = now;
        }

        synchronized long tryTake(long now) {
            refill(now);
            if (tokens >= 1) {
                tokens -= 1;
                return 0;
            }
            return (long) Math.ceil((1 - tokens) / tokensPerMilli / 1000);
        }

        synchronized boolean isFull(long now) {
            refill(now);
            return tokens >= capacity;
        }

        private void refill(long now) {
            tokens = Math.min(capacity, tokens + Math.max(0, now - updatedAt) * tokensPerMilli);
            updatedAt = now;
        }
    }
}
