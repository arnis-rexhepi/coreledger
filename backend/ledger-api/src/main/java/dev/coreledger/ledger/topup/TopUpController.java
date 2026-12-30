package dev.coreledger.ledger.topup;

import dev.coreledger.ledger.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Card top-ups through Stripe's hosted payment page (test mode only). */
@Tag(name = "Card top-ups")
@RestController
@RequestMapping("/api/v1/top-ups")
public class TopUpController {

    private final CardTopUpService service;
    private final CurrentUser currentUser;

    public TopUpController(CardTopUpService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** Whether card top-ups are switched on, and the smallest and largest amount allowed. */
    @Operation(summary = "Card top-up options")
    @GetMapping("/options")
    public TopUpDtos.TopUpOptions options() {
        return service.options();
    }

    /** Starts a card top-up and returns the Stripe page to send the customer to. */
    @Operation(summary = "Start a card top-up")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TopUpDtos.TopUpStarted start(@Valid @RequestBody TopUpDtos.TopUpStartRequest request) {
        return service.start(currentUser.require(), request);
    }

    /** Checks with Stripe how the payment ended and adds the money if it went through. Safe to repeat. */
    @Operation(summary = "Confirm a card top-up after returning from Stripe")
    @PostMapping("/confirm")
    public TopUpDtos.TopUpDto confirm(@Valid @RequestBody TopUpDtos.TopUpConfirmRequest request) {
        return service.confirm(currentUser.require(), request.sessionId().trim());
    }
}
