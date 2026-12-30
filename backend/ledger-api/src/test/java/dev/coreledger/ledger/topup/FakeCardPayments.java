package dev.coreledger.ledger.topup;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Stands in for Stripe in tests: payment pages live in memory and are "paid" by the test itself. */
class FakeCardPayments implements CardPayments {

    static final String VALID_SIGNATURE = "valid-signature";

    private final Map<String, Checkout> pages = new ConcurrentHashMap<>();
    private final AtomicInteger counter = new AtomicInteger();

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public Checkout startCheckout(CheckoutRequest request) {
        String id = "cs_test_fake_" + counter.incrementAndGet();
        Checkout page = new Checkout(
                id,
                "https://checkout.stripe.test/" + id,
                request.topUpId().toString(),
                false,
                request.amountMinor(),
                request.currency());
        pages.put(id, page);
        return page;
    }

    @Override
    public Checkout findCheckout(String checkoutId) {
        Checkout page = pages.get(checkoutId);
        if (page == null) {
            throw ApiException.notFound("Checkout");
        }
        return page;
    }

    @Override
    public Optional<String> completedCheckoutFromCallback(String payload, String signature) {
        if (!VALID_SIGNATURE.equals(signature)) {
            throw new ApiException(ErrorCode.INVALID_CALLBACK, "The callback signature is not valid");
        }
        return payload.startsWith("completed:")
                ? Optional.of(payload.substring("completed:".length()))
                : Optional.empty();
    }

    /** The customer finished paying on the payment page. */
    void pay(String checkoutId) {
        pages.computeIfPresent(
                checkoutId,
                (_, page) -> new Checkout(
                        page.id(), page.url(), page.reference(), true, page.amountMinor(), page.currency()));
    }

    /** The provider reports a different amount than was started, as a tampered or buggy page would. */
    void payDifferentAmount(String checkoutId, long amountMinor) {
        pages.computeIfPresent(
                checkoutId,
                (_, page) -> new Checkout(page.id(), page.url(), page.reference(), true, amountMinor, page.currency()));
    }

    /** The page id from the URL the customer was sent to. */
    static String idFrom(String checkoutUrl) {
        return checkoutUrl.substring(checkoutUrl.lastIndexOf('/') + 1);
    }
}
