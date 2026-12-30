package dev.coreledger.ledger.operations;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.security.ratelimit.RateLimitRule;
import dev.coreledger.ledger.security.ratelimit.RateLimiter;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** The token buckets allow a burst up to the limit, then refill evenly over the window. */
class RateLimiterTest {

    private static final RateLimitRule RULE =
            new RateLimitRule("test", 3, Duration.ofMinutes(1), RateLimitRule.KeyBy.IP);

    private final RateLimiter limiter = new RateLimiter();
    private final Instant start = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void allowsTheLimitThenSaysHowLongToWait() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("1.2.3.4", RULE, start)).isZero();
        }
        // One token comes back every 20 seconds (3 per minute).
        assertThat(limiter.tryAcquire("1.2.3.4", RULE, start)).isEqualTo(Duration.ofSeconds(20));
    }

    @Test
    void tokensComeBackOverTime() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("1.2.3.4", RULE, start);
        }
        assertThat(limiter.tryAcquire("1.2.3.4", RULE, start.plusSeconds(20))).isZero();
        assertThat(limiter.tryAcquire("1.2.3.4", RULE, start.plusSeconds(20))).isPositive();
    }

    @Test
    void eachClientHasItsOwnBucket() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("1.2.3.4", RULE, start);
        }
        assertThat(limiter.tryAcquire("5.6.7.8", RULE, start)).isZero();
    }
}
