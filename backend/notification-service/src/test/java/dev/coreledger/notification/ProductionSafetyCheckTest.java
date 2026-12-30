package dev.coreledger.notification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProductionSafetyCheckTest {

    @Test
    void safeSettingsPass() {
        assertThat(ProductionSafetyCheck.problems(
                        "x".repeat(40), "https://api.example.com/.well-known/jwks.json", "a-real-password"))
                .isEmpty();
    }

    @Test
    void theExampleSettingsFromTheRepositoryAreRefused() {
        assertThat(ProductionSafetyCheck.problems(
                        "local-events-secret-change-me", "http://localhost:8080/.well-known/jwks.json", "coreledger"))
                .containsExactly(
                        "EVENTS_HTTP_SECRET is still the example value from .env.example",
                        "LEDGER_JWKS_URI must be an https:// address",
                        "DATABASE_PASSWORD is still the example value from .env.example");
    }

    @Test
    void anEmptyEventsSecretIsAllowedBecauseItTurnsTheEndpointOff() {
        assertThat(ProductionSafetyCheck.problems("", "https://api.example.com/.well-known/jwks.json", "pw"))
                .isEmpty();
    }
}
