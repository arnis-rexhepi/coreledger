package dev.coreledger.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stops the service from starting in production when a secret is missing or still one of the
 * values published in .env.example, which everyone can read in the public repository.
 */
@Component
class ProductionSafetyCheck {

    // The secrets .env.example and compose.yaml ship with. Never valid in production.
    static final Set<String> EXAMPLE_VALUES = Set.of("local-events-secret-change-me", "coreledger");

    // The events secret is compared on every request, so it must be too long to guess.
    static final int MIN_SECRET_LENGTH = 32;

    ProductionSafetyCheck(
            @Value("${coreledger.run-mode:local}") String runMode,
            @Value("${coreledger.events-http-secret:}") String eventsHttpSecret,
            @Value("${coreledger.ledger-jwks-uri:}") String ledgerJwksUri,
            @Value("${spring.datasource.password:}") String databasePassword) {
        if (!"production".equalsIgnoreCase(runMode.trim())) {
            return;
        }
        List<String> problems = problems(eventsHttpSecret, ledgerJwksUri, databasePassword);
        if (!problems.isEmpty()) {
            // Only setting names are listed, never their values, so the log can't leak a secret.
            throw new IllegalStateException(
                    "APP_ENV=production, but the notification service is not safe to start:\n - "
                            + String.join("\n - ", problems));
        }
    }

    /** Everything wrong with these settings, one readable line per problem. */
    static List<String> problems(String eventsHttpSecret, String ledgerJwksUri, String databasePassword) {
        List<String> problems = new ArrayList<>();
        // Empty is allowed: it turns the HTTP event endpoint off (events then arrive through Kafka).
        if (!eventsHttpSecret.isBlank()) {
            if (isExample(eventsHttpSecret)) {
                problems.add("EVENTS_HTTP_SECRET is still the example value from .env.example");
            } else if (eventsHttpSecret.length() < MIN_SECRET_LENGTH) {
                problems.add("EVENTS_HTTP_SECRET must be at least " + MIN_SECRET_LENGTH + " characters");
            }
        }
        if (!ledgerJwksUri.startsWith("https://")) {
            problems.add("LEDGER_JWKS_URI must be an https:// address");
        }
        if (isExample(databasePassword)) {
            problems.add("DATABASE_PASSWORD is still the example value from .env.example");
        }
        return problems;
    }

    private static boolean isExample(String value) {
        String trimmed = value.trim();
        return EXAMPLE_VALUES.contains(trimmed)
                || trimmed.toLowerCase(Locale.ROOT).contains("change-me");
    }
}
