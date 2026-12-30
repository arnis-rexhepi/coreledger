package dev.coreledger.ledger.topup;

import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Card payments through Stripe Checkout, Stripe's hosted payment page. Test keys only. */
@Component
class StripeCardPayments implements CardPayments {

    private static final Logger log = LoggerFactory.getLogger(StripeCardPayments.class);

    private final StripeClient client;
    private final String webhookSecret;

    StripeCardPayments(CoreLedgerProperties properties) {
        String secretKey = properties.cardTopUps().stripeSecretKey().trim();
        refuseLiveKey(secretKey);
        this.client = secretKey.isEmpty() ? null : new StripeClient(secretKey);
        this.webhookSecret = properties.cardTopUps().stripeWebhookSecret().trim();
    }

    /** This project never charges real cards: a live key stops the API from starting at all. */
    static void refuseLiveKey(String secretKey) {
        if (secretKey.contains("_live_")) {
            throw new IllegalStateException(
                    "STRIPE_SECRET_KEY is a live key. CoreLedger only accepts Stripe test keys (sk_test_...).");
        }
    }

    @Override
    public boolean enabled() {
        return client != null;
    }

    @Override
    public Checkout startCheckout(CheckoutRequest request) {
        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                // Cards only: the demo is about card top-ups, and Stripe's test cards are documented for everyone.
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
                .setClientReferenceId(request.topUpId().toString())
                .putMetadata("topUpId", request.topUpId().toString())
                .setSuccessUrl(request.successUrl())
                .setCancelUrl(request.cancelUrl())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(request.currency().toLowerCase(Locale.ROOT))
                                .setUnitAmount(request.amountMinor())
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("CoreLedger top-up")
                                        .build())
                                .build())
                        .build())
                .build();
        // The top-up id as idempotency key: if this call is retried, Stripe returns the same page.
        RequestOptions options = RequestOptions.builder()
                .setIdempotencyKey("top-up-" + request.topUpId())
                .build();
        try {
            return toCheckout(requireClient().v1().checkout().sessions().create(params, options));
        } catch (StripeException e) {
            throw unavailable("start a payment page", e);
        }
    }

    @Override
    public Checkout findCheckout(String checkoutId) {
        try {
            return toCheckout(requireClient().v1().checkout().sessions().retrieve(checkoutId));
        } catch (StripeException e) {
            throw unavailable("look up a payment page", e);
        }
    }

    @Override
    public Optional<String> completedCheckoutFromCallback(String payload, String signature) {
        if (webhookSecret.isEmpty()) {
            throw ApiException.notFound("Endpoint");
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, webhookSecret);
        } catch (SignatureVerificationException e) {
            throw new ApiException(ErrorCode.INVALID_CALLBACK, "The callback signature is not valid");
        }
        if (!"checkout.session.completed".equals(event.getType())) {
            return Optional.empty();
        }
        // Only the session id is taken from the callback; its details are fetched from Stripe again.
        return event.getDataObjectDeserializer()
                .getObject()
                .filter(Session.class::isInstance)
                .map(object -> ((Session) object).getId());
    }

    private StripeClient requireClient() {
        if (client == null) {
            throw new ApiException(ErrorCode.CARD_PAYMENTS_UNAVAILABLE, "Card top-ups are not switched on");
        }
        return client;
    }

    // Logged with Stripe's own message and request id, which help support find the call; never the key.
    private static ApiException unavailable(String action, StripeException e) {
        log.warn("Stripe could not {}: {} (request {})", action, e.getMessage(), e.getRequestId());
        return new ApiException(
                ErrorCode.CARD_PAYMENTS_UNAVAILABLE, "The card payment service is not answering. Please try again.");
    }

    private static Checkout toCheckout(Session session) {
        return new Checkout(
                session.getId(),
                session.getUrl(),
                session.getClientReferenceId(),
                "paid".equals(session.getPaymentStatus()),
                session.getAmountTotal() == null ? 0 : session.getAmountTotal(),
                session.getCurrency() == null ? "" : session.getCurrency().toUpperCase(Locale.ROOT));
    }
}
