package dev.coreledger.ledger.user;

import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

/** A person who can sign in: a customer or a member of bank staff. */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    private int failedLoginAttempts;

    private Instant lockedUntil;

    // Encrypted with SecretCipher; null until two-factor sign-in is set up.
    private String totpSecret;

    private Instant totpEnabledAt;

    private String totpPendingSecret;

    private Long totpLastStep;

    private Instant passwordChangedAt;

    @Column(nullable = false)
    private boolean demo;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected User() {}

    public User(String email, String passwordHash, String fullName, Role role, Instant now) {
        this.email = email.trim().toLowerCase();
        this.passwordHash = passwordHash;
        this.fullName = fullName.trim();
        this.role = role;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** True while the user is locked out after too many wrong passwords. */
    public boolean isLockedAt(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /** Counts a wrong password and locks the user for a while once the limit is reached. */
    public void recordFailedLogin(Instant now, int maxAttempts, Duration lockout) {
        failedLoginAttempts++;
        if (failedLoginAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockout);
            failedLoginAttempts = 0;
        }
        updatedAt = now;
    }

    public void recordSuccessfulLogin(Instant now) {
        failedLoginAttempts = 0;
        lockedUntil = null;
        updatedAt = now;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    /** Marks a shared demo user, whose password and sign-in settings stay fixed. */
    public void markAsDemo() {
        this.demo = true;
    }

    public boolean isDemo() {
        return demo;
    }

    public boolean isStaff() {
        return role.isStaff();
    }

    /** True once the user has confirmed an authenticator app. */
    public boolean hasTwoFactor() {
        return totpEnabledAt != null && totpSecret != null;
    }

    /** Turns on two-factor sign-in with an (encrypted) secret whose first code was just checked. */
    public void enableTwoFactor(String encryptedSecret, Long usedStep, Instant now) {
        totpSecret = encryptedSecret;
        totpEnabledAt = now;
        totpPendingSecret = null;
        totpLastStep = usedStep;
        updatedAt = now;
    }

    public void disableTwoFactor(Instant now) {
        totpSecret = null;
        totpEnabledAt = null;
        totpPendingSecret = null;
        totpLastStep = null;
        updatedAt = now;
    }

    /** Remembers which time window a code was used for, so that code can't be used again. */
    public void recordTwoFactorStep(long step, Instant now) {
        totpLastStep = step;
        updatedAt = now;
    }

    /** Keeps a secret the user is setting up until they confirm it with a code. */
    public void startTwoFactorSetup(String encryptedSecret, Instant now) {
        totpPendingSecret = encryptedSecret;
        updatedAt = now;
    }

    public void changePassword(String newHash, Instant now) {
        passwordHash = newHash;
        passwordChangedAt = now;
        updatedAt = now;
    }

    public void rename(String newName, Instant now) {
        fullName = newName.trim();
        updatedAt = now;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getTotpSecret() {
        return totpSecret;
    }

    public Instant getTotpEnabledAt() {
        return totpEnabledAt;
    }

    public String getTotpPendingSecret() {
        return totpPendingSecret;
    }

    public Long getTotpLastStep() {
        return totpLastStep;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }
}
