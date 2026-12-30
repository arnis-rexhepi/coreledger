package dev.coreledger.ledger.auth;

import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A sign-in that passed the password check and now waits for a two-factor code. The browser holds
 * a random token for it (we keep only the hash). It expires quickly and allows only a few attempts.
 */
@Entity
@Table(name = "login_challenges")
public class LoginChallenge extends BaseEntity {

    /** Why the code is asked for. */
    public enum Purpose {
        /** The user already has an authenticator app and types its code. */
        VERIFY,
        /** The user (bank staff) must add an authenticator app before they can sign in. */
        ENROLL
    }

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false, unique = true)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Purpose purpose;

    private String pendingSecret;

    private int attempts;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant consumedAt;

    @Column(nullable = false)
    private Instant createdAt;

    protected LoginChallenge() {}

    LoginChallenge(
            UUID userId, String tokenHash, Purpose purpose, String pendingSecret, Instant expiresAt, Instant now) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.purpose = purpose;
        this.pendingSecret = pendingSecret;
        this.expiresAt = expiresAt;
        this.createdAt = now;
    }

    /** True while the challenge can still be answered. */
    boolean isOpenAt(Instant now, int maxAttempts) {
        return consumedAt == null && expiresAt.isAfter(now) && attempts < maxAttempts;
    }

    void recordFailedAttempt() {
        attempts++;
    }

    void consume(Instant now) {
        consumedAt = now;
    }

    UUID getUserId() {
        return userId;
    }

    Purpose getPurpose() {
        return purpose;
    }

    String getPendingSecret() {
        return pendingSecret;
    }

    int getAttempts() {
        return attempts;
    }

    Instant getExpiresAt() {
        return expiresAt;
    }
}
