package dev.coreledger.events;

import java.time.Instant;
import java.util.UUID;

/** A customer account was opened. */
public record AccountOpened(
        UUID accountId, String accountNumber, UUID customerId, String accountName, String currency, Instant openedAt)
        implements LedgerEvent {

    @Override
    public String aggregateId() {
        return accountId.toString();
    }
}
