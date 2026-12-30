package dev.coreledger.ledger.topup;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives Stripe's callbacks. Open to the internet, so every call must carry Stripe's signature,
 * and only the payment page id is taken from it: the details are fetched from Stripe again.
 */
@Hidden
@RestController
public class StripeWebhookController {

    private final CardTopUpService service;

    public StripeWebhookController(CardTopUpService service) {
        this.service = service;
    }

    /** Handles one Stripe event. The body must stay exactly as sent, or the signature won't match. */
    @PostMapping("/api/v1/webhooks/stripe")
    public ResponseEntity<Void> receive(
            @RequestBody String payload,
            @RequestHeader(name = "Stripe-Signature", defaultValue = "") String signature) {
        service.handleCallback(payload, signature);
        return ResponseEntity.ok().build();
    }
}
