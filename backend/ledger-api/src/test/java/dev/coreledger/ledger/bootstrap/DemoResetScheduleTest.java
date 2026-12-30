package dev.coreledger.ledger.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class DemoResetScheduleTest {

    private static final String NIGHTLY = "0 0 3 * * *";
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    @Test
    void aResetIsMissedWhenThe3amRunFellWhileTheServerSlept() {
        Instant lastReset = Instant.parse("2026-12-10T02:00:00Z"); // 03:00 in Berlin
        Instant wokeUpNextMorning = Instant.parse("2026-12-11T08:00:00Z");

        assertThat(DemoReset.missed(NIGHTLY, BERLIN, lastReset, wokeUpNextMorning))
                .isTrue();
    }

    @Test
    void nothingIsMissedBeforeTheNextRunIsDue() {
        Instant lastReset = Instant.parse("2026-12-10T02:00:00Z");
        Instant laterThatDay = Instant.parse("2026-12-10T21:00:00Z");

        assertThat(DemoReset.missed(NIGHTLY, BERLIN, lastReset, laterThatDay)).isFalse();
    }

    @Test
    void theScheduleIsReadInTheBanksTimeZone() {
        // 02:30 UTC is already past 03:00 in Berlin, but not yet in UTC.
        Instant lastReset = Instant.parse("2026-12-09T12:00:00Z");
        Instant now = Instant.parse("2026-12-10T02:30:00Z");

        assertThat(DemoReset.missed(NIGHTLY, BERLIN, lastReset, now)).isTrue();
        assertThat(DemoReset.missed(NIGHTLY, ZoneId.of("UTC"), lastReset, now)).isFalse();
    }
}
