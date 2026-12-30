package dev.coreledger.ledger.user;

import java.time.Instant;
import java.util.UUID;

/**
 * Public view of a user. Never contains the password hash or two-factor secret. {@code demo} marks
 * a shared demo user, whose sign-in settings can't be changed.
 */
public record UserDto(
        UUID id, String email, String fullName, Role role, boolean twoFactorEnabled, boolean demo, Instant createdAt) {

    public static UserDto of(User user) {
        return new UserDto(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.hasTwoFactor(),
                user.isDemo(),
                user.getCreatedAt());
    }
}
