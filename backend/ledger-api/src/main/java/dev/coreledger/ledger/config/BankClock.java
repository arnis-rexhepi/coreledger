package dev.coreledger.ledger.config;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.function.Supplier;

/**
 * The application's clock. Normally it is the system clock in UTC.
 *
 * <p>{@link #runAt} lets one thread pretend it is a different moment. Only the demo data seeder
 * and tests use it, to create realistic history in the past or run "next month's" scheduled
 * transfers. Because the override is per thread, real requests running at the same time always
 * see the real time.
 */
public final class BankClock extends Clock {

    private final Clock system;
    private final ThreadLocal<Instant> pinned = new ThreadLocal<>();

    public BankClock(Clock system) {
        this.system = system;
    }

    /** Runs the work while this thread's clock shows {@code moment}. */
    public <T> T runAt(Instant moment, Supplier<T> work) {
        Instant previous = pinned.get();
        pinned.set(moment);
        try {
            return work.get();
        } finally {
            if (previous == null) {
                pinned.remove();
            } else {
                pinned.set(previous);
            }
        }
    }

    @Override
    public Instant instant() {
        Instant moment = pinned.get();
        return moment != null ? moment : system.instant();
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        BankClock source = this;
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return zone;
            }

            @Override
            public Clock withZone(ZoneId other) {
                return source.withZone(other);
            }

            @Override
            public Instant instant() {
                return source.instant();
            }
        };
    }
}
