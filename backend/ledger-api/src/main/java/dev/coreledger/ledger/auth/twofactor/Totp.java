package dev.coreledger.ledger.auth.twofactor;

import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Time-based one-time codes (TOTP, RFC 6238), the 6-digit codes shown by apps like Google
 * Authenticator. Both sides share a secret; the code is an HMAC of the current 30-second window.
 */
public final class Totp {

    static final int PERIOD_SECONDS = 30;
    static final int DIGITS = 6;
    // Accept the window before and after the current one, so a phone clock that is a few
    // seconds off, or a code typed just as it changes, still works.
    private static final int ALLOWED_DRIFT = 1;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {}

    /** A new random secret in Base32, the format authenticator apps expect. */
    public static String newSecret() {
        byte[] bytes = new byte[20];
        RANDOM.nextBytes(bytes);
        return Base32.encode(bytes);
    }

    /** The link an authenticator app reads from a QR code to add the account. */
    public static String otpauthUri(String issuer, String accountName, String secret) {
        String label = encode(issuer) + ":" + encode(accountName);
        return "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + encode(issuer) + "&algorithm=SHA1&digits="
                + DIGITS + "&period=" + PERIOD_SECONDS;
    }

    /** The 30-second window number for a moment in time. */
    public static long stepAt(Instant time) {
        return Math.floorDiv(time.getEpochSecond(), PERIOD_SECONDS);
    }

    /** The code for one window, as a zero-padded string. */
    public static String codeFor(String secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(Base32.decode(secret), "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            // "Dynamic truncation" from the RFC: the last 4 bits pick where to read 31 bits from.
            int offset = hash[hash.length - 1] & 0x0F;
            int binary = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            return String.format("%0" + DIGITS + "d", binary % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Checks a code against the windows around {@code now}. Returns the matching window so the
     * caller can refuse it next time, or empty if the code is wrong. Windows up to and including
     * {@code lastUsedStep} are refused, so a code seen over someone's shoulder can't be reused.
     */
    public static OptionalLong verify(String secret, String code, Instant now, Long lastUsedStep) {
        String digits = code == null ? "" : code.replace(" ", "");
        if (!digits.matches("\\d{" + DIGITS + "}")) {
            return OptionalLong.empty();
        }
        long current = stepAt(now);
        for (long step = current - ALLOWED_DRIFT; step <= current + ALLOWED_DRIFT; step++) {
            if (lastUsedStep != null && step <= lastUsedStep) {
                continue;
            }
            // Constant-time comparison, so response timing doesn't reveal how many digits matched.
            if (MessageDigest.isEqual(
                    codeFor(secret, step).getBytes(StandardCharsets.US_ASCII),
                    digits.getBytes(StandardCharsets.US_ASCII))) {
                return OptionalLong.of(step);
            }
        }
        return OptionalLong.empty();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
