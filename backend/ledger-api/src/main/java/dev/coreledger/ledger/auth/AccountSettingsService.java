package dev.coreledger.ledger.auth;

import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.auth.twofactor.SecretCipher;
import dev.coreledger.ledger.auth.twofactor.Totp;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserDto;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Things a signed-in user changes about their own account: name, password, two-factor sign-in, and
 * the list of places they are signed in. Wrong passwords or codes here are 400 errors, not 401, so
 * the web app doesn't mistake them for an expired session.
 */
@Service
public class AccountSettingsService {

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final SecretCipher cipher;
    private final AuditService audit;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public AccountSettingsService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder,
            SecretCipher cipher,
            AuditService audit,
            CoreLedgerProperties properties,
            Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.cipher = cipher;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
    }

    /** Changes the user's display name. */
    @Transactional
    public UserDto updateProfile(AuthenticatedUser actor, SettingsDtos.UpdateProfile request) {
        User user = loadChangeable(actor);
        user.rename(request.fullName(), clock.instant());
        audit.record(AuditAction.PROFILE_UPDATED, "USER", user.getId(), Map.of());
        return UserDto.of(user);
    }

    /** Changes the password and signs the user out everywhere except here. */
    @Transactional
    public SettingsDtos.SignedOut changePassword(
            AuthenticatedUser actor, UUID currentSession, SettingsDtos.ChangePassword request) {
        User user = loadChangeable(actor);
        requirePassword(user, request.currentPassword(), "currentPassword");
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw invalid("newPassword", "The new password must be different from the current one.");
        }
        Instant now = clock.instant();
        user.changePassword(passwordEncoder.encode(request.newPassword()), now);
        int revoked = refreshTokens.revokeAllForUser(user.getId(), currentSession, now);
        audit.record(AuditAction.PASSWORD_CHANGED, "USER", user.getId(), Map.of("otherSessionsEnded", revoked));
        return new SettingsDtos.SignedOut(revoked);
    }

    /** Creates a new authenticator secret. It only takes effect once a code from it is confirmed. */
    @Transactional
    public SettingsDtos.TwoFactorSetup startTwoFactorSetup(AuthenticatedUser actor) {
        User user = loadChangeable(actor);
        if (user.hasTwoFactor()) {
            throw invalid("code", "Two-factor sign-in is already on.");
        }
        String secret = Totp.newSecret();
        user.startTwoFactorSetup(cipher.encrypt(secret), clock.instant());
        return new SettingsDtos.TwoFactorSetup(
                secret, Totp.otpauthUri(properties.security().twoFactorIssuer(), user.getEmail(), secret));
    }

    /** Turns two-factor sign-in on after checking the first code from the new secret. */
    @Transactional
    public UserDto confirmTwoFactor(AuthenticatedUser actor, SettingsDtos.TwoFactorCode request) {
        User user = loadChangeable(actor);
        String pending = user.getTotpPendingSecret();
        if (pending == null) {
            throw invalid("code", "Start the setup again to get a new code.");
        }
        Instant now = clock.instant();
        OptionalLong step = Totp.verify(cipher.decrypt(pending), request.code(), now, null);
        if (step.isEmpty()) {
            throw invalid("code", "That code is not right. Check your app and try again.");
        }
        user.enableTwoFactor(pending, step.getAsLong(), now);
        audit.record(AuditAction.TWO_FACTOR_ENABLED, "USER", user.getId(), Map.of());
        return UserDto.of(user);
    }

    /** Turns two-factor sign-in off. Needs both the password and a current code. Staff can't turn it off. */
    @Transactional
    public UserDto disableTwoFactor(AuthenticatedUser actor, SettingsDtos.DisableTwoFactor request) {
        User user = loadChangeable(actor);
        if (user.isStaff()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Bank staff must keep two-factor sign-in turned on.");
        }
        if (!user.hasTwoFactor()) {
            return UserDto.of(user);
        }
        requirePassword(user, request.password(), "password");
        Instant now = clock.instant();
        if (Totp.verify(cipher.decrypt(user.getTotpSecret()), request.code(), now, user.getTotpLastStep())
                .isEmpty()) {
            throw invalid("code", "That code is not right. Check your app and try again.");
        }
        user.disableTwoFactor(now);
        audit.record(AuditAction.TWO_FACTOR_DISABLED, "USER", user.getId(), Map.of());
        return UserDto.of(user);
    }

    /** Every place the user is signed in, the current one marked. */
    @Transactional(readOnly = true)
    public List<SettingsDtos.Session> sessions(AuthenticatedUser actor, UUID currentSession) {
        // Everyone in a public demo shares the demo users, so they see only their own session,
        // never where other visitors are signed in from.
        boolean demo = load(actor).isDemo();
        return refreshTokens.findActiveSessions(actor.id(), clock.instant()).stream()
                .filter(token -> !demo || token.getFamilyId().equals(currentSession))
                .map(token -> new SettingsDtos.Session(
                        token.getFamilyId(),
                        token.getUserAgent(),
                        token.getIpAddress(),
                        token.getSessionStartedAt(),
                        token.getCreatedAt(),
                        token.getFamilyId().equals(currentSession)))
                .toList();
    }

    /** Signs out one session. Only the user's own sessions can be ended. */
    @Transactional
    public void revokeSession(AuthenticatedUser actor, UUID sessionId) {
        loadChangeable(actor);
        if (!refreshTokens.existsFamilyForUser(sessionId, actor.id())) {
            throw ApiException.notFound("Session");
        }
        refreshTokens.revokeFamily(sessionId, clock.instant());
        audit.record(AuditAction.SESSION_REVOKED, "SESSION", sessionId, Map.of());
    }

    /** Signs out every session except the one making this request. */
    @Transactional
    public SettingsDtos.SignedOut revokeOtherSessions(AuthenticatedUser actor, UUID currentSession) {
        loadChangeable(actor);
        int revoked = refreshTokens.revokeAllForUser(actor.id(), currentSession, clock.instant());
        audit.record(AuditAction.SESSION_REVOKED, "USER", actor.id(), Map.of("sessions", revoked));
        return new SettingsDtos.SignedOut(revoked);
    }

    private User load(AuthenticatedUser actor) {
        return users.findById(actor.id()).orElseThrow(() -> ApiException.notFound("User"));
    }

    /** Loads the user for a change to their sign-in settings, refusing shared demo users. */
    private User loadChangeable(AuthenticatedUser actor) {
        User user = load(actor);
        if (user.isDemo()) {
            throw new ApiException(
                    ErrorCode.FORBIDDEN,
                    "This is a shared demo account, so its sign-in settings can't be changed. "
                            + "Open your own account to try this.");
        }
        return user;
    }

    private void requirePassword(User user, String password, String field) {
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw invalid(field, "The password is not right.");
        }
    }

    private static ApiException invalid(String field, String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message, Map.of("field", field));
    }
}
