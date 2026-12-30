package dev.coreledger.ledger.config;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.config.CoreLedgerProperties.Events.Transport;
import dev.coreledger.ledger.config.ProductionSafetyCheck.Settings;
import org.junit.jupiter.api.Test;

class ProductionSafetyCheckTest {

    private static final String STRONG = "x".repeat(40);

    /** Settings as they should look on the live server. */
    private static Settings safe() {
        return new Settings(
                "-----BEGIN PRIVATE KEY-----",
                "a-real-encryption-key",
                STRONG,
                "a-real-database-password",
                true,
                Transport.HTTP,
                "https://notifications.example.com/internal/events",
                STRONG,
                "admin@example.com",
                "a-long-real-admin-password",
                true,
                "a-real-demo-password",
                "A-REAL-TOTP-SECRET",
                "sk_test_example",
                "https://coreledger.example.com");
    }

    @Test
    void safeSettingsPass() {
        assertThat(ProductionSafetyCheck.problems(safe())).isEmpty();
    }

    @Test
    void theExampleSettingsFromTheRepositoryAreRefused() {
        Settings example = new Settings(
                "",
                "",
                "local-proxy-secret-change-me",
                "coreledger",
                false,
                Transport.HTTP,
                "http://localhost:8081/internal/events",
                "local-events-secret-change-me",
                "admin@example.com",
                "change-me-please-123",
                true,
                "demo-password-123",
                "R65ZQY4SZD5MMEA4QUIZM3OBEJICGV6N",
                "",
                "http://localhost:3000");

        assertThat(ProductionSafetyCheck.problems(example))
                .containsExactly(
                        "JWT_PRIVATE_KEY is not set",
                        "DATA_ENCRYPTION_KEY is not set",
                        "API_PROXY_SECRET is still the example value from .env.example",
                        "DATABASE_PASSWORD is still the example value from .env.example",
                        "RATE_LIMITS_ENABLED must not be false",
                        "EVENTS_HTTP_SECRET is still the example value from .env.example",
                        "EVENTS_HTTP_URL must be an https:// address",
                        "ADMIN_PASSWORD is still the example value from .env.example",
                        "DEMO_PASSWORD is still the example value from .env.example",
                        "DEMO_STAFF_TOTP_SECRET is still the example value from .env.example");
    }

    @Test
    void sharedSecretsMustBeLongEnoughToResistGuessing() {
        Settings shortSecret =
                new Settings("key", "key", "short", "db", true, Transport.KAFKA, "", "", "", "", false, "", "", "", "");

        assertThat(ProductionSafetyCheck.problems(shortSecret))
                .containsExactly("API_PROXY_SECRET must be at least 32 characters");
    }

    @Test
    void cardTopUpsOnlyRunWithATestKeyAndAPublicReturnAddress() {
        Settings live = new Settings(
                "key",
                "key",
                STRONG,
                "db",
                true,
                Transport.KAFKA,
                "",
                "",
                "",
                "",
                false,
                "",
                "",
                "sk_live_abc",
                "http://localhost:3000");

        assertThat(ProductionSafetyCheck.problems(live))
                .containsExactly(
                        "STRIPE_SECRET_KEY must be a Stripe test key (sk_test_...)",
                        "PUBLIC_WEB_URL must be an https:// address");
    }

    @Test
    void problemsNameTheSettingButNeverItsValue() {
        Settings leaky = new Settings(
                "key",
                "key",
                "my-secret-change-me-please",
                "db",
                true,
                Transport.KAFKA,
                "",
                "",
                "",
                "",
                false,
                "",
                "",
                "",
                "");

        assertThat(ProductionSafetyCheck.problems(leaky))
                .singleElement()
                .asString()
                .contains("API_PROXY_SECRET")
                .doesNotContain("my-secret");
    }
}
