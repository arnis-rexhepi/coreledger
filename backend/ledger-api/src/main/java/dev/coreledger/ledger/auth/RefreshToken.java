package dev.coreledger.ledger.auth;

import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * A stored refresh token (only its SHA-256 hash). Tokens rotate: each use returns a new one and
 * revokes the old one. All tokens from one sign-in share a family id, so if a revoked token is
 * ever used again (a sign it was stolen) the whole family can be revoked at once.
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken extends BaseEntity {

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false, unique = true)
    private String tokenHash;

    @Column(nullable = false)
    private UUID familyId;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant rotatedAt;

    private Instant revokedAt;

    @Column(nullable = false)
    private Instant createdAt;

    // When the user signed in. Copied to every token in the family.
    @Column(nullable = false)
    private Instant sessionStartedAt;

    private String userAgent;

    private String ipAddress;

    protected RefreshToken() {}

    RefreshToken(
            UUID userId,
            String tokenHash,
            UUID familyId,
            Instant expiresAt,
            Instant createdAt,
            Instant sessionStartedAt,
            String userAgent,
            String ipAddress) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.familyId = familyId;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.sessionStartedAt = sessionStartedAt;
        this.userAgent = userAgent;
        this.ipAddress = ipAddress;
    }

    boolean isRevoked() {
        return revokedAt != null;
    }

    boolean isRotated() {
        return rotatedAt != null;
    }

    boolean wasRotatedWithin(Duration grace, Instant now) {
        return rotatedAt != null && !rotatedAt.plus(grace).isBefore(now);
    }

    void markRotated(Instant now) {
        if (rotatedAt == null) {
            rotatedAt = now;
        }
    }

    boolean isExpiredAt(Instant now) {
        return !expiresAt.isAfter(now);
    }

    UUID getUserId() {
        return userId;
    }

    UUID getFamilyId() {
        return familyId;
    }

    Instant getExpiresAt() {
        return expiresAt;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getSessionStartedAt() {
        return sessionStartedAt;
    }

    String getUserAgent() {
        return userAgent;
    }

    String getIpAddress() {
        return ipAddress;
    }
}
