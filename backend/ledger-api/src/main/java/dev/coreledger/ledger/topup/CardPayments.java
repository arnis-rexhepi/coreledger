package dev.coreledger.ledger.topup;

import java.util.Optional;
import java.util.UUID;

/**
 * The card payment provider, seen from the ledger. Stripe is the real one; tests use a fake, so
 * they run without a network or a Stripe account.
 */
public interface CardPayments {

    /** False when no provider is configured; the app then hides card top-ups. */
    boolean enabled();

    /** Starts a hosted payment page for one top-up and returns where to send the customer. */
    Checkout startCheckout(CheckoutRequest request);

    /** Asks the provider itself how a payment page ended. The browser's word is never trusted. */
    Checkout findCheckout(String checkoutId);

    /**
     * Checks that a callback really came from the provider and, if it reports a finished payment
     * page, returns that page's id. Throws when the signature is wrong.
     */
    Optional<String> completedCheckoutFromCallback(String payload, String signature);

    /** What the ledger asks for: an amount in minor units, and where the customer goes afterwards. */
    record CheckoutRequest(UUID topUpId, long amountMinor, String currency, String successUrl, String cancelUrl) {}

    /**
     * A hosted payment page. {@code reference} is the top-up id the page was created for, and
     * {@code paid} is only true once the provider has the money.
     */
    record Checkout(String id, String url, String reference, boolean paid, long amountMinor, String currency) {}
}
