package dev.coreledger.ledger.security.ratelimit;

import java.time.Duration;

/** How many requests of one kind a single client may send per time window. */
public record RateLimitRule(String name, int limit, Duration window, KeyBy keyBy) {

    /** What counts as "one client" for this rule. */
    public enum KeyBy {
        /** The IP address. Used before sign-in, when there is no user yet. */
        IP,
        /** The signed-in user, falling back to the IP address for anonymous requests. */
        USER
    }
}
