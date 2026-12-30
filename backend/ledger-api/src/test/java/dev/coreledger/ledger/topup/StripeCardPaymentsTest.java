package dev.coreledger.ledger.topup;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class StripeCardPaymentsTest {

    @Test
    void liveKeysStopTheApiFromStarting() {
        assertThatThrownBy(() -> StripeCardPayments.refuseLiveKey("sk_live_abc"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("only accepts Stripe test keys")
                .hasMessageNotContaining("abc");
        assertThatThrownBy(() -> StripeCardPayments.refuseLiveKey("rk_live_abc"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testKeysAndNoKeyAreAccepted() {
        assertThatCode(() -> StripeCardPayments.refuseLiveKey("sk_test_abc")).doesNotThrowAnyException();
        assertThatCode(() -> StripeCardPayments.refuseLiveKey("")).doesNotThrowAnyException();
    }
}
