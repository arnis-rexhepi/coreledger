package dev.coreledger.ledger.common;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Creates time-ordered UUIDs (version 7). New ids land at the end of database indexes
 * instead of random spots, which keeps inserts fast, and they still can't be guessed.
 */
public final class Ids {

    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {}

    /** Returns a new UUIDv7. */
    public static UUID newId() {
        long millis = System.currentTimeMillis();
        long randomA = RANDOM.nextLong();
        long randomB = RANDOM.nextLong();

        // 48 bits of time, then the version (7), then 12 random bits.
        long mostSigBits = (millis << 16) | 0x7000L | (randomA & 0x0FFFL);
        // The variant bits "10", then 62 random bits.
        long leastSigBits = (randomB & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(mostSigBits, leastSigBits);
    }
}
