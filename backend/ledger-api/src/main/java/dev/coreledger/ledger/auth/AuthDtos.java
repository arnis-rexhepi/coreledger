package dev.coreledger.ledger.auth;

import dev.coreledger.ledger.user.UserDto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Request and response bodies for sign-up and sign-in. */
public final class AuthDtos {

    private AuthDtos() {}

    /** New customer sign-up. Also opens their first account in the chosen currency. */
    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,

            @NotBlank @Size(min = 10, max = 128, message = "must be at least 10 characters")
            String password,

            @NotBlank @Size(max = 120) String fullName,

            @Pattern(regexp = "[A-Za-z]{3}", message = "must be a 3-letter currency code") @Nullable
            String currency) {}

    public record LoginRequest(
            @NotBlank @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String password) {}

    public record RefreshRequest(@NotBlank @Size(max = 200) String refreshToken) {}

    /** The second sign-in step: the code from an authenticator app. */
    public record TwoFactorRequest(
            @NotBlank @Size(max = 200) String challengeToken,

            @NotBlank @Pattern(regexp = "\\s*\\d{3}\\s?\\d{3}\\s*", message = "must be the 6-digit code")
            String code) {}

    /** Tokens for a signed-in user. The web app keeps both in httpOnly cookies. */
    public record TokenResponse(
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt,
            UserDto user) {}

    /** What happens after the password was checked. */
    public enum SignInStep {
        /** Signed in; tokens are included. */
        AUTHENTICATED,
        /** The user must type the code from their authenticator app. */
        TWO_FACTOR_REQUIRED,
        /** Staff without an authenticator app must add one first; the secret is included. */
        TWO_FACTOR_SETUP_REQUIRED
    }

    /**
     * The result of a password check. Either tokens, or a challenge to answer with
     * {@code POST /api/v1/auth/two-factor}.
     */
    public record SignInResponse(
            SignInStep step,
            @Nullable TokenResponse tokens,
            @Nullable TwoFactorChallenge challenge) {}

    /** A pending two-factor sign-in. Secret and link are only sent when an app must be added. */
    public record TwoFactorChallenge(
            String challengeToken,
            Instant expiresAt,
            @Nullable String secret,
            @Nullable String otpauthUri) {}
}
