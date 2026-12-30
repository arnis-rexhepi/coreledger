package dev.coreledger.ledger.payee;

import dev.coreledger.ledger.payee.PayeeDtos.CreatePayeeRequest;
import dev.coreledger.ledger.payee.PayeeDtos.PayeeDto;
import dev.coreledger.ledger.payee.PayeeDtos.RecentRecipientDto;
import dev.coreledger.ledger.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The customer's saved contacts. */
@Tag(name = "Contacts")
@RestController
@RequestMapping("/api/v1/payees")
public class PayeeController {

    private final PayeeService service;
    private final CurrentUser currentUser;

    public PayeeController(PayeeService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** Lists saved contacts, sorted by nickname. */
    @Operation(summary = "List saved contacts")
    @GetMapping
    public List<PayeeDto> list() {
        return service.list(currentUser.require());
    }

    /** Lists people paid recently who aren't saved yet. */
    @Operation(summary = "List recent recipients")
    @GetMapping("/recent")
    public List<RecentRecipientDto> recent() {
        return service.recent(currentUser.require());
    }

    /** Saves another customer's account as a contact. */
    @Operation(summary = "Save a contact")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PayeeDto create(@Valid @RequestBody CreatePayeeRequest request) {
        return service.create(currentUser.require(), request);
    }

    /** Removes a saved contact. */
    @Operation(summary = "Remove a contact")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(currentUser.require(), id);
    }
}
