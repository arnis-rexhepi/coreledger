package dev.coreledger.ledger.request;

import dev.coreledger.ledger.idempotency.IdempotencyService.IdempotentResult;
import dev.coreledger.ledger.request.PaymentRequestDtos.CreatePaymentRequest;
import dev.coreledger.ledger.request.PaymentRequestDtos.PayPaymentRequest;
import dev.coreledger.ledger.request.PaymentRequestDtos.PaymentRequestDto;
import dev.coreledger.ledger.request.PaymentRequestDtos.PublicPaymentRequestDto;
import dev.coreledger.ledger.security.CurrentUser;
import dev.coreledger.ledger.transaction.TransactionDtos.TransactionDto;
import dev.coreledger.ledger.transaction.TransactionViews;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** "Pay me" links: create, list, cancel, preview and pay. */
@Tag(name = "Payment requests")
@RestController
@RequestMapping("/api/v1/payment-requests")
@Validated
public class PaymentRequestController {

    private final PaymentRequestService service;
    private final TransactionViews views;
    private final CurrentUser currentUser;

    public PaymentRequestController(PaymentRequestService service, TransactionViews views, CurrentUser currentUser) {
        this.service = service;
        this.views = views;
        this.currentUser = currentUser;
    }

    /** Lists the customer's own requests, newest first. */
    @Operation(summary = "List your payment requests")
    @GetMapping
    public List<PaymentRequestDto> list() {
        return service.list(currentUser.require());
    }

    /** Creates a link asking to be paid into one of your accounts. */
    @Operation(summary = "Create a payment request")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentRequestDto create(@Valid @RequestBody CreatePaymentRequest request) {
        return service.create(currentUser.require(), request);
    }

    /** Stops a link from being paid. */
    @Operation(summary = "Cancel a payment request")
    @PostMapping("/{id}/cancel")
    public PaymentRequestDto cancel(@PathVariable UUID id) {
        return service.cancel(currentUser.require(), id);
    }

    /** What anyone with the link sees. Needs no sign-in. */
    @Operation(summary = "Preview a payment request by its link code")
    @GetMapping("/public/{code}")
    public PublicPaymentRequestDto preview(@PathVariable @Size(max = 64) String code) {
        return service.preview(code);
    }

    /** Pays a request from one of your accounts. */
    @Operation(summary = "Pay a payment request")
    @PostMapping("/public/{code}/pay")
    public ResponseEntity<TransactionDto> pay(
            @Parameter(description = "Unique per attempt; reuse it when retrying")
                    @RequestHeader(value = "Idempotency-Key", required = false)
                    String idempotencyKey,
            @PathVariable @Size(max = 64) String code,
            @Valid @RequestBody PayPaymentRequest request) {
        IdempotentResult result = service.pay(currentUser.require(), code, request.sourceAccountId(), idempotencyKey);
        TransactionDto body = views.transaction(result.transaction());
        if (result.replayed()) {
            return ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }
}
