package dev.coreledger.ledger.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.auth.twofactor.Totp;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Two-factor codes, checked against the published test values of RFC 6238. */
class TotpTest {

    // "12345678901234567890" in Base32: the SHA-1 secret used by the RFC's test vectors.
    private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    @Test
    void matchesTheRfcTestVectors() {
        // The RFC lists 8-digit codes; the last 6 digits are the 6-digit code.
        assertThat(Totp.codeFor(RFC_SECRET, Totp.stepAt(Instant.ofEpochSecond(59))))
                .isEqualTo("287082");
        assertThat(Totp.codeFor(RFC_SECRET, Totp.stepAt(Instant.ofEpochSecond(1111111109))))
                .isEqualTo("081804");
        assertThat(Totp.codeFor(RFC_SECRET, Totp.stepAt(Instant.ofEpochSecond(2000000000))))
                .isEqualTo("279037");
    }

    @Test
    void acceptsTheNeighbouringWindowsButNothingFurther() {
        Instant now = Instant.ofEpochSecond(1_800_000_000L);
        long step = Totp.stepAt(now);
        assertThat(Totp.verify(RFC_SECRET, Totp.codeFor(RFC_SECRET, step - 1), now, null))
                .hasValue(step - 1);
        assertThat(Totp.verify(RFC_SECRET, Totp.codeFor(RFC_SECRET, step + 1), now, null))
                .hasValue(step + 1);
        assertThat(Totp.verify(RFC_SECRET, Totp.codeFor(RFC_SECRET, step - 2), now, null))
                .isEmpty();
    }

    @Test
    void refusesACodeFromAWindowThatWasAlreadyUsed() {
        Instant now = Instant.ofEpochSecond(1_800_000_000L);
        long step = Totp.stepAt(now);
        assertThat(Totp.verify(RFC_SECRET, Totp.codeFor(RFC_SECRET, step), now, step))
                .isEmpty();
    }

    @Test
    void ignoresSpacesAndRejectsAnythingThatIsNotSixDigits() {
        Instant now = Instant.ofEpochSecond(1_800_000_000L);
        String code = Totp.codeFor(RFC_SECRET, Totp.stepAt(now));
        assertThat(Totp.verify(RFC_SECRET, code.substring(0, 3) + " " + code.substring(3), now, null))
                .isPresent();
        assertThat(Totp.verify(RFC_SECRET, "12345", now, null)).isEmpty();
        assertThat(Totp.verify(RFC_SECRET, "abcdef", now, null)).isEmpty();
    }

    @Test
    void newSecretsAreLongEnoughAndDifferent() {
        String first = Totp.newSecret();
        assertThat(first).hasSize(32).matches("[A-Z2-7]+");
        assertThat(Totp.newSecret()).isNotEqualTo(first);
    }
}
