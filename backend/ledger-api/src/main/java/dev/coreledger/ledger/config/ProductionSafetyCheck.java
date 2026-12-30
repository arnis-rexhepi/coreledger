package dev.coreledger.ledger.config;

import dev.coreledger.ledger.config.CoreLedgerProperties.Events.Transport;
import dev.coreledger.ledger.config.CoreLedgerProperties.RunMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stops the API from starting in production when a secret is missing or still one of the values
 * published in .env.example. The repository is public, so those values are known to everyone.
 * Locally nothing is checked, because the API fills the gaps with development-only values.
 */
@Component
public class ProductionSafetyCheck {

    // Every secret that .env.example and compose.yaml ship with. Never valid in production.
    static final Set<String> EXAMPLE_VALUES = Set.of(
            "change-me-please-123",
            "demo-password-123",
            "R65ZQY4SZD5MMEA4QUIZM3OBEJICGV6N",
            "local-proxy-secret-change-me",
            "local-events-secret-change-me",
            "coreledger");

    // Shared secrets are compared on every request, so they must be too long to guess.
    static final int MIN_SHARED_SECRET_LENGTH = 32;

    public ProductionSafetyCheck(
            CoreLedgerProperties properties, @Value("${spring.datasource.password:}") String databasePassword) {
        if (properties.runMode() != RunMode.PRODUCTION) {
            return;
        }
        List<String> problems = problems(Settings.from(properties, databasePassword));
        if (!problems.isEmpty()) {
            // Only setting names are listed, never their values, so the log can't leak a secret.
            throw new IllegalStateException(
                    "APP_ENV=production, but the API is not safe to start:\n - " + String.join("\n - ", problems));
        }
    }

    /** Everything wrong with these settings, as one readable line per problem. */
    static List<String> problems(Settings settings) {
        List<String> problems = new ArrayList<>();
        required(problems, "JWT_PRIVATE_KEY", settings.jwtPrivateKey());
        required(problems, "DATA_ENCRYPTION_KEY", settings.dataEncryptionKey());
        sharedSecret(problems, "API_PROXY_SECRET", settings.proxySecret());
        notExample(problems, "DATABASE_PASSWORD", settings.databasePassword());
        if (!settings.rateLimitsEnabled()) {
            problems.add("RATE_LIMITS_ENABLED must not be false");
        }
        if (settings.eventTransport() == Transport.HTTP) {
            sharedSecret(problems, "EVENTS_HTTP_SECRET", settings.eventsHttpSecret());
            if (!settings.eventsHttpUrl().startsWith("https://")) {
                problems.add("EVENTS_HTTP_URL must be an https:// address");
            }
        }
        if (!settings.adminEmail().isBlank()) {
            notExample(problems, "ADMIN_PASSWORD", settings.adminPassword());
        }
        if (settings.demoData()) {
            notExample(problems, "DEMO_PASSWORD", settings.demoPassword());
            notExample(problems, "DEMO_STAFF_TOTP_SECRET", settings.demoStaffTotpSecret());
        }
        if (!settings.stripeSecretKey().isBlank()) {
            if (!settings.stripeSecretKey().startsWith("sk_test_")
                    && !settings.stripeSecretKey().startsWith("rk_test_")) {
                problems.add("STRIPE_SECRET_KEY must be a Stripe test key (sk_test_...)");
            }
            // Stripe sends customers back here after paying, so it must be the real public address.
            if (!settings.publicWebUrl().startsWith("https://")) {
                problems.add("PUBLIC_WEB_URL must be an https:// address");
            }
        }
        return problems;
    }

    private static void required(List<String> problems, String name, String value) {
        if (value.isBlank()) {
            problems.add(name + " is not set");
        }
    }

    private static void notExample(List<String> problems, String name, String value) {
        if (isExample(value)) {
            problems.add(name + " is still the example value from .env.example");
        }
    }

    private static void sharedSecret(List<String> problems, String name, String value) {
        if (value.isBlank()) {
            problems.add(name + " is not set");
        } else if (isExample(value)) {
            problems.add(name + " is still the example value from .env.example");
        } else if (value.length() < MIN_SHARED_SECRET_LENGTH) {
            problems.add(name + " must be at least " + MIN_SHARED_SECRET_LENGTH + " characters");
        }
    }

    private static boolean isExample(String value) {
        String trimmed = value.trim();
        return EXAMPLE_VALUES.contains(trimmed)
                || trimmed.toLowerCase(Locale.ROOT).contains("change-me");
    }

    /** The settings this check looks at, gathered in one place so tests can build them directly. */
    record Settings(
            String jwtPrivateKey,
            String dataEncryptionKey,
            String proxySecret,
            String databasePassword,
            boolean rateLimitsEnabled,
            Transport eventTransport,
            String eventsHttpUrl,
            String eventsHttpSecret,
            String adminEmail,
            String adminPassword,
            boolean demoData,
            String demoPassword,
            String demoStaffTotpSecret,
            String stripeSecretKey,
            String publicWebUrl) {

        static Settings from(CoreLedgerProperties properties, String databasePassword) {
            var security = properties.security();
            var events = properties.events();
            var bootstrap = properties.bootstrap();
            return new Settings(
                    security.jwtPrivateKey(),
                    security.dataEncryptionKey(),
                    security.proxySecret(),
                    databasePassword,
                    properties.rateLimits().enabled(),
                    events.transport(),
                    events.httpUrl(),
                    events.httpSecret(),
                    bootstrap.adminEmail(),
                    bootstrap.adminPassword(),
                    bootstrap.demoData(),
                    bootstrap.demoPassword(),
                    bootstrap.demoStaffTotpSecret(),
                    properties.cardTopUps().stripeSecretKey(),
                    properties.publicWebUrl());
        }
    }
}
