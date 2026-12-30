package dev.coreledger.events;

import java.time.Instant;
import java.util.UUID;

/** An account moved between ACTIVE, FROZEN and CLOSED. */
public record AccountStatusChanged(
        UUID accountId,
        String accountNumber,
        UUID customerId,
        String previousStatus,
        String newStatus,
        String reason,
        Instant changedAt)
        implements LedgerEvent {

    @Override
    public String aggregateId() {
        return accountId.toString();
    }
}
