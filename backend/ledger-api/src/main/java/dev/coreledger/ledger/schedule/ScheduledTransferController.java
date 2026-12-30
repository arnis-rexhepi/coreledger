package dev.coreledger.ledger.schedule;

import dev.coreledger.ledger.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The customer's scheduled and recurring transfers. */
@Tag(name = "Scheduled transfers")
@RestController
@RequestMapping("/api/v1/scheduled-transfers")
public class ScheduledTransferController {

    private final ScheduledTransferService service;
    private final CurrentUser currentUser;

    public ScheduledTransferController(ScheduledTransferService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** Lists all of the customer's scheduled transfers, newest first. */
    @Operation(summary = "List scheduled transfers")
    @GetMapping
    public List<ScheduledTransferDto> list() {
        return service.list(currentUser.require());
    }

    /** Creates a one-off future transfer or a repeating one. */
    @Operation(summary = "Schedule a transfer")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ScheduledTransferDto create(@Valid @RequestBody ScheduledTransferRequest request) {
        return service.create(currentUser.require(), request);
    }

    /** Stops all future runs. */
    @Operation(summary = "Cancel a scheduled transfer")
    @PostMapping("/{id}/cancel")
    public ScheduledTransferDto cancel(@PathVariable UUID id) {
        return service.cancel(currentUser.require(), id);
    }
}
