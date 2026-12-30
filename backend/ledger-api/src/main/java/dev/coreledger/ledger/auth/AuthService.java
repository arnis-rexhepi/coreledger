package dev.coreledger.ledger.auth;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountRequests;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.auth.twofactor.SecretCipher;
import dev.coreledger.ledger.auth.twofactor.Totp;
import dev.coreledger.ledger.common.Ids;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.web.ClientInfo;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.TokenService;
import dev.coreledger.ledger.transaction.TransactionService;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserDto;
import dev.coreledger.ledger.user.UserRepository;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign-up, sign-in (with two-factor codes), token refresh and sign-out. */
@Service
public class AuthService {

    /** Which sign-in page a request came from. Customers and staff each have their own. */
    public enum Portal {
        CUSTOMER,
        STAFF
    }

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final LoginChallengeRepository challenges;
    private final AccountService accountService;
    private final TransactionService transactionService;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final SecretCipher cipher;
    private final AuditService audit;
    private final CoreLedgerProperties properties;
    private final Clock clock;
    // Compared against when the email is unknown, so a wrong email takes as long as a wrong password
    // and response times don't reveal which emails are registered.
    private final String dummyHash;

    public AuthService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            LoginChallengeRepository challenges,
            AccountService accountService,
            TransactionService transactionService,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            SecretCipher cipher,
            AuditService audit,
            CoreLedgerProperties properties,
            Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.challenges = challenges;
        this.accountService = accountService;
        this.transactionService = transactionService;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.cipher = cipher;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("timing-equalizer-" + UUID.randomUUID());
    }

    /** Creates a customer, opens their first account and signs them in. */
    @Transactional
    public AuthDtos.TokenResponse register(AuthDtos.RegisterRequest request) {
        if (users.existsByEmail(request.email().trim())) {
            throw new ApiException(ErrorCode.EMAIL_TAKEN, "An account with this email already exists");
        }
        User user = new User(
                request.email(),
                passwordEncoder.encode(request.password()),
                request.fullName(),
                Role.CUSTOMER,
                clock.instant());
        users.save(user);
        audit.recordFor(user, AuditAction.USER_REGISTERED, Map.of("email", user.getEmail()));
        String currency = request.currency() == null ? "EUR" : request.currency();
        AccountDto account =
                accountService.openForNewCustomer(user, new AccountRequests.Open("Main account", currency));
        giveWelcomeMoney(user, account);
        return startSession(user);
    }

    private void giveWelcomeMoney(User user, AccountDto account) {
        if (properties.welcome().amount().signum() <= 0) {
            return;
        }
        Money amount = Money.fromDecimal(
                properties.welcome().amount(), Currency.getInstance(account.currency()), RoundingMode.HALF_EVEN);
        transactionService.welcomeCredit(user, account.id(), amount);
    }

    /**
     * Checks email and password. Wrong passwords are counted, and after too many the user is locked
     * out for a while. The error is the same for an unknown email, a wrong password and an account
     * that belongs to the other sign-in page, so the page reveals nothing about who has an account.
     * Users with two-factor sign-in (all staff) get a challenge instead of tokens.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthDtos.SignInResponse signIn(AuthDtos.LoginRequest request, Portal portal) {
        Instant now = clock.instant();
        User user = checkPassword(request, now);
        if (user.isStaff() != (portal == Portal.STAFF)) {
            // The password was right, so this isn't guessing; it isn't counted towards a lockout.
            audit.recordAnonymous(
                    AuditAction.LOGIN_FAILED,
                    user.getId(),
                    user.getEmail(),
                    Map.of("reason", "wrong sign-in page", "portal", portal.name()));
            throw invalidCredentials();
        }
        if (user.hasTwoFactor()) {
            return challenge(user, LoginChallenge.Purpose.VERIFY, null, now);
        }
        if (user.isStaff()) {
            // Staff can't work without two-factor sign-in, so the first sign-in sets it up.
            return challenge(user, LoginChallenge.Purpose.ENROLL, Totp.newSecret(), now);
        }
        user.recordSuccessfulLogin(now);
        audit.recordFor(user, AuditAction.LOGIN_SUCCEEDED, Map.of());
        return new AuthDtos.SignInResponse(AuthDtos.SignInStep.AUTHENTICATED, startSession(user), null);
    }

    /**
     * Finishes a sign-in with the code from the authenticator app. Wrong codes count towards the
     * same lockout as wrong passwords, and each challenge allows only a few tries.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthDtos.TokenResponse completeTwoFactor(AuthDtos.TwoFactorRequest request) {
        Instant now = clock.instant();
        int maxAttempts = properties.security().twoFactorMaxAttempts();
        LoginChallenge challenge = challenges
                .findByHashForUpdate(TokenHashes.sha256(request.challengeToken()))
                .filter(found -> found.isOpenAt(now, maxAttempts))
                .orElseThrow(AuthService::challengeExpired);
        User user = users.findById(challenge.getUserId()).orElseThrow(AuthService::challengeExpired);
        if (user.isLockedAt(now)) {
            throw locked(user);
        }
        boolean enrolling = challenge.getPurpose() == LoginChallenge.Purpose.ENROLL;
        String encryptedSecret = enrolling ? challenge.getPendingSecret() : user.getTotpSecret();
        if (encryptedSecret == null) {
            throw challengeExpired();
        }
        OptionalLong step = Totp.verify(
                cipher.decrypt(encryptedSecret), request.code(), now, enrolling ? null : user.getTotpLastStep());
        if (step.isEmpty()) {
            challenge.recordFailedAttempt();
            user.recordFailedLogin(
                    now,
                    properties.security().maxFailedLogins(),
                    properties.security().lockoutDuration());
            audit.recordAnonymous(AuditAction.TWO_FACTOR_FAILED, user.getId(), user.getEmail(), Map.of());
            int left = Math.max(0, maxAttempts - challenge.getAttempts());
            throw new ApiException(
                    ErrorCode.INVALID_TWO_FACTOR_CODE,
                    left > 0 ? "That code is not right. Check your app and try again." : "Too many wrong codes.",
                    Map.of("attemptsLeft", left));
        }
        challenge.consume(now);
        if (enrolling) {
            user.enableTwoFactor(encryptedSecret, step.getAsLong(), now);
            audit.recordFor(user, AuditAction.TWO_FACTOR_ENABLED, Map.of());
        } else {
            user.recordTwoFactorStep(step.getAsLong(), now);
        }
        user.recordSuccessfulLogin(now);
        audit.recordFor(user, AuditAction.LOGIN_SUCCEEDED, Map.of("twoFactor", true));
        return startSession(user);
    }

    /** Swaps a refresh token for a new access and refresh token pair. */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthDtos.TokenResponse refresh(String rawRefreshToken) {
        Instant now = clock.instant();
        RefreshToken token = refreshTokens
                .findByHashForUpdate(TokenHashes.sha256(rawRefreshToken))
                .orElseThrow(AuthService::invalidRefreshToken);
        if (token.isRevoked() || token.isExpiredAt(now)) {
            throw invalidRefreshToken();
        }
        if (token.isRotated() && !token.wasRotatedWithin(properties.security().refreshReuseGrace(), now)) {
            // A token that was swapped a while ago is being used again: someone may have stolen it,
            // so every token from this sign-in stops working.
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            audit.recordAnonymous(
                    AuditAction.REFRESH_TOKEN_REUSED, token.getUserId(), null, Map.of("family", token.getFamilyId()));
            throw invalidRefreshToken();
        }
        // A token swapped only seconds ago means two requests from the same browser refreshed at
        // once. Both get a working pair instead of the user being signed out.
        token.markRotated(now);
        User user = users.findById(token.getUserId()).orElseThrow(AuthService::invalidRefreshToken);
        return issueTokens(user, token.getFamilyId(), token.getSessionStartedAt(), now);
    }

    /** Revokes the refresh token and every other token from the same sign-in. */
    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByHashForUpdate(TokenHashes.sha256(rawRefreshToken)).ifPresent(token -> {
            refreshTokens.revokeFamily(token.getFamilyId(), clock.instant());
            users.findById(token.getUserId()).ifPresent(user -> audit.recordFor(user, AuditAction.LOGOUT, Map.of()));
        });
    }

    private User checkPassword(AuthDtos.LoginRequest request, Instant now) {
        Optional<User> found = users.findByEmail(request.email().trim());
        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyHash);
            audit.recordAnonymous(
                    AuditAction.LOGIN_FAILED, null, request.email().trim(), Map.of("reason", "unknown email"));
            throw invalidCredentials();
        }
        User user = found.get();
        if (user.isLockedAt(now)) {
            audit.recordAnonymous(AuditAction.LOGIN_LOCKED, user.getId(), user.getEmail(), Map.of());
            throw locked(user);
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            // Saved even though we throw: the caller doesn't roll back for ApiException.
            user.recordFailedLogin(
                    now,
                    properties.security().maxFailedLogins(),
                    properties.security().lockoutDuration());
            audit.recordAnonymous(
                    AuditAction.LOGIN_FAILED, user.getId(), user.getEmail(), Map.of("reason", "wrong password"));
            throw invalidCredentials();
        }
        return user;
    }

    private AuthDtos.SignInResponse challenge(
            User user, LoginChallenge.Purpose purpose, String newSecret, Instant now) {
        String rawToken = TokenHashes.newToken();
        Instant expiresAt = now.plus(properties.security().twoFactorChallengeTtl());
        String pending = newSecret == null ? null : cipher.encrypt(newSecret);
        challenges.save(
                new LoginChallenge(user.getId(), TokenHashes.sha256(rawToken), purpose, pending, expiresAt, now));
        String uri = newSecret == null
                ? null
                : Totp.otpauthUri(properties.security().twoFactorIssuer(), user.getEmail(), newSecret);
        AuthDtos.SignInStep step = purpose == LoginChallenge.Purpose.ENROLL
                ? AuthDtos.SignInStep.TWO_FACTOR_SETUP_REQUIRED
                : AuthDtos.SignInStep.TWO_FACTOR_REQUIRED;
        return new AuthDtos.SignInResponse(
                step, null, new AuthDtos.TwoFactorChallenge(rawToken, expiresAt, newSecret, uri));
    }

    private AuthDtos.TokenResponse startSession(User user) {
        Instant now = clock.instant();
        return issueTokens(user, Ids.newId(), now, now);
    }

    private AuthDtos.TokenResponse issueTokens(User user, UUID sessionId, Instant sessionStartedAt, Instant now) {
        if (user.isStaff()
                && !sessionStartedAt
                        .plus(properties.security().staffSessionMaxAge())
                        .isAfter(now)) {
            throw invalidRefreshToken();
        }
        TokenService.AccessToken accessToken = tokenService.issueAccessToken(user, sessionId);
        String rawRefresh = TokenHashes.newToken();
        Instant refreshExpiresAt = refreshExpiry(user, sessionStartedAt, now);
        refreshTokens.save(new RefreshToken(
                user.getId(),
                TokenHashes.sha256(rawRefresh),
                sessionId,
                refreshExpiresAt,
                now,
                sessionStartedAt,
                ClientInfo.userAgent(),
                ClientInfo.ip()));
        return new AuthDtos.TokenResponse(
                accessToken.value(), accessToken.expiresAt(), rawRefresh, refreshExpiresAt, UserDto.of(user));
    }

    /**
     * Customers stay signed in for days. A staff refresh token only lives as long as the idle
     * timeout, so a staff session ends after that much time without a request, and never outlives
     * the maximum session length.
     */
    private Instant refreshExpiry(User user, Instant sessionStartedAt, Instant now) {
        CoreLedgerProperties.Security security = properties.security();
        if (!user.isStaff()) {
            return now.plus(security.refreshTokenTtl());
        }
        Instant idle = now.plus(security.staffIdleTimeout());
        Instant hardStop = sessionStartedAt.plus(security.staffSessionMaxAge());
        return idle.isBefore(hardStop) ? idle : hardStop;
    }

    private static ApiException locked(User user) {
        return new ApiException(
                ErrorCode.LOGIN_LOCKED,
                "Too many failed attempts. Try again after a few minutes.",
                Map.of("lockedUntil", user.getLockedUntil().toString()));
    }

    private static ApiException invalidCredentials() {
        return new ApiException(ErrorCode.INVALID_CREDENTIALS, "Email or password is incorrect");
    }

    private static ApiException challengeExpired() {
        return new ApiException(
                ErrorCode.TWO_FACTOR_CHALLENGE_EXPIRED, "This sign-in has expired. Please enter your password again.");
    }

    private static ApiException invalidRefreshToken() {
        return new ApiException(ErrorCode.INVALID_REFRESH_TOKEN, "Your session has expired. Please sign in again.");
    }
}
