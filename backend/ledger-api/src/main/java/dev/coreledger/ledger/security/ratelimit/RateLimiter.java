package dev.coreledger.ledger.security.ratelimit;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Token buckets kept in memory. Each key (an IP address or a user) gets a bucket that holds up to
 * {@code limit} tokens and refills evenly over the window; every request takes one token. This
 * allows short bursts but caps the average rate.
 *
 * <p>The buckets live in this one process, which is right for a single API instance. Several
 * instances behind a load balancer would need a shared store such as Redis.
 */
public class RateLimiter {

    // Above this many keys, buckets that have refilled completely are dropped; they hold no state.
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    /** Takes a token for the key. Returns how long to wait if there is none, or zero if allowed. */
    public Duration tryAcquire(String key, RateLimitRule rule, Instant now) {
        if (buckets.size() > CLEANUP_THRESHOLD) {
            buckets.values().removeIf(bucket -> bucket.isFullAt(now));
        }
        Bucket bucket = buckets.computeIfAbsent(rule.name() + ":" + key, _ -> new Bucket(rule, now));
        return bucket.take(now);
    }

    /** One bucket. Synchronized because requests for the same key can arrive at the same time. */
    private static final class Bucket {

        private final double capacity;
        private final double tokensPerNano;
        private double tokens;
        private Instant updatedAt;

        Bucket(RateLimitRule rule, Instant now) {
            this.capacity = rule.limit();
            this.tokensPerNano = rule.limit() / (double) rule.window().toNanos();
            this.tokens = capacity;
            this.updatedAt = now;
        }

        synchronized Duration take(Instant now) {
            refill(now);
            if (tokens >= 1) {
                tokens -= 1;
                return Duration.ZERO;
            }
            return Duration.ofNanos((long) Math.ceil((1 - tokens) / tokensPerNano));
        }

        synchronized boolean isFullAt(Instant now) {
            refill(now);
            return tokens >= capacity;
        }

        private void refill(Instant now) {
            long elapsed = Duration.between(updatedAt, now).toNanos();
            if (elapsed > 0) {
                tokens = Math.min(capacity, tokens + elapsed * tokensPerNano);
                updatedAt = now;
            }
        }
    }
}
