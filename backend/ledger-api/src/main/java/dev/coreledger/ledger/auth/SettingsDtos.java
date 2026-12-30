package dev.coreledger.ledger.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Request and response bodies for a user's own settings: profile, password, two-factor and sessions. */
public final class SettingsDtos {

    private SettingsDtos() {}

    public record UpdateProfile(@NotBlank @Size(max = 120) String fullName) {}

    public record ChangePassword(
            @NotBlank @Size(max = 128) String currentPassword,

            @NotBlank @Size(min = 10, max = 128, message = "must be at least 10 characters")
            String newPassword) {}

    /** A new authenticator secret to scan or type into the app. */
    public record TwoFactorSetup(String secret, String otpauthUri) {}

    public record TwoFactorCode(
            @NotBlank @Pattern(regexp = "\\s*\\d{3}\\s?\\d{3}\\s*", message = "must be the 6-digit code")
            String code) {}

    public record DisableTwoFactor(
            @NotBlank @Size(max = 128) String password,

            @NotBlank @Pattern(regexp = "\\s*\\d{3}\\s?\\d{3}\\s*", message = "must be the 6-digit code")
            String code) {}

    /** A place where the user is signed in. */
    public record Session(
            UUID id,
            @Nullable String userAgent,
            @Nullable String ipAddress,
            Instant startedAt,
            Instant lastActiveAt,
            boolean current) {}

    public record SignedOut(int sessions) {}
}
