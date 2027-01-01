package dev.coreledger.ledger.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * CoreLedger's settings, read from the {@code coreledger.*} keys in application.yml or environment
 * variables. The background jobs' on/off switch and cron schedules are listed there too, but the jobs
 * read them directly, because Spring's scheduling annotations take plain property placeholders.
 */
@ConfigurationProperties("coreledger")
public record CoreLedgerProperties(
        @DefaultValue Security security,
        @DefaultValue Limits limits,
        @DefaultValue Welcome welcome,
        @DefaultValue Fraud fraud,
        @DefaultValue Outbox outbox,
        @DefaultValue Events events,
        @DefaultValue Bootstrap bootstrap,
        @DefaultValue RateLimits rateLimits,
        @DefaultValue Demo demo,
        @DefaultValue CardTopUps cardTopUps,
        // Where customers use the web app. Stripe sends them back here after a card payment.
        @DefaultValue("http://localhost:3000") String publicWebUrl,
        @DefaultValue("UTC") ZoneId bankZone,
        // PRODUCTION turns on the startup check that refuses missing or example secrets.
        @DefaultValue("LOCAL") RunMode runMode) {

    /** Where the API runs. Only PRODUCTION is strict about secrets; LOCAL fills gaps for convenience. */
    public enum RunMode {
        LOCAL,
        PRODUCTION
    }

    /** Per-client request limits. Only switched off in tests that send many requests quickly. */
    public record RateLimits(@DefaultValue("true") boolean enabled) {}

    /** The public demo: its data is wiped and created again on a schedule, so it stays tidy. */
    public record Demo(
            @DefaultValue("false") boolean resetEnabled,
            // Spring cron: second minute hour day month weekday. Default: every night at 03:00.
            @DefaultValue("0 0 3 * * *") String resetCron) {}

    /** Token and sign-in settings. */
    public record Security(
            @DefaultValue("coreledger") String issuer,
            @DefaultValue("15m") Duration accessTokenTtl,
            @DefaultValue("7d") Duration refreshTokenTtl,
            // How long a just-swapped refresh token is still accepted, for parallel requests from one browser.
            @DefaultValue("20s") Duration refreshReuseGrace,
            // PKCS#8 PEM. When empty a key is generated at startup, which is fine for local development only.
            @DefaultValue("") String jwtPrivateKey,
            @DefaultValue("5") int maxFailedLogins,
            @DefaultValue("15m") Duration lockoutDuration,
            // Staff get short-lived tokens and are signed out after this long without any request.
            @DefaultValue("5m") Duration staffAccessTokenTtl,
            @DefaultValue("15m") Duration staffIdleTimeout,
            // A staff session ends after this long even when it is in use, like a work shift.
            @DefaultValue("8h") Duration staffSessionMaxAge,
            // How long someone has to type their two-factor code after the password was accepted.
            @DefaultValue("5m") Duration twoFactorChallengeTtl,
            @DefaultValue("5") int twoFactorMaxAttempts,
            // Name shown next to the account in authenticator apps.
            @DefaultValue("CoreLedger") String twoFactorIssuer,
            // 32 random bytes in Base64, used to encrypt two-factor secrets at rest.
            @DefaultValue("") String dataEncryptionKey,
            // Shared with the web app. Only requests carrying it may say which browser IP they come from.
            @DefaultValue("") String proxySecret) {}

    /**
     * Card top-ups through Stripe's hosted payment page. Off while no secret key is set. Only test
     * keys are accepted, so no real card can ever be charged.
     */
    public record CardTopUps(
            @DefaultValue("") String stripeSecretKey,
            // Lets Stripe confirm payments directly. Optional: the return from Stripe's page also confirms them.
            @DefaultValue("") String stripeWebhookSecret,
            @DefaultValue("1") BigDecimal minAmount,
            @DefaultValue("1000") BigDecimal maxAmount) {

        public boolean enabled() {
            return !stripeSecretKey.isBlank();
        }
    }

    /**
     * Play money that new customers find in their first account, in major units of its currency,
     * so they can try everything straight away. Zero switches it off.
     */
    public record Welcome(@DefaultValue("1000") BigDecimal amount) {}

    /** Default daily outgoing limit for new accounts, in major units (e.g. 10000.00 EUR). */
    public record Limits(@DefaultValue("10000") BigDecimal defaultDailyLimit) {}

    /** Thresholds for the simple fraud rules. The large-amount threshold must be below the daily limit to ever fire. */
    public record Fraud(
            @DefaultValue("5000") BigDecimal largeAmountThreshold,
            @DefaultValue("5") int velocityMaxTransactions,
            @DefaultValue("10m") Duration velocityWindow) {}

    /** How the outbox relay polls for new events. */
    public record Outbox(
            @DefaultValue("100") int batchSize,
            @DefaultValue("500ms") Duration pollInterval) {}

    /**
     * Where events go: KAFKA in Docker, HTTP straight to the notification service where no broker
     * is available (the free live demo), LOG in tests.
     */
    public record Events(
            @DefaultValue("KAFKA") Transport transport,
            // For HTTP: the notification service's event endpoint and the secret it expects.
            @DefaultValue("") String httpUrl,
            @DefaultValue("") String httpSecret) {
        public enum Transport {
            KAFKA,
            HTTP,
            LOG
        }
    }

    /** First admin user and optional demo data, created on startup if missing. */
    public record Bootstrap(
            @DefaultValue("") String adminEmail,
            @DefaultValue("") String adminPassword,
            @DefaultValue("Bank Operations") String adminName,
            @DefaultValue("false") boolean demoData,
            @DefaultValue("") String demoPassword,
            // A demo operator (staff who can review but not change accounts) for the public demo.
            @DefaultValue("riley.morgan@example.com") String demoStaffEmail,
            // The demo operator signs in with two-factor too; the web app's demo button knows this secret.
            @DefaultValue("") String demoStaffTotpSecret) {}
}
