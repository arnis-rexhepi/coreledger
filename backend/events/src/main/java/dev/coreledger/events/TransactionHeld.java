package dev.coreledger.events;

import java.time.Instant;
import java.util.UUID;

/** A transaction was stopped by a fraud rule and waits for a staff review. */
public record TransactionHeld(
        UUID transactionId,
        String transactionType,
        String amount,
        String currency,
        UUID sourceAccountId,
        UUID customerId,
        String reason,
        Instant heldAt)
        implements LedgerEvent {

    @Override
    public String aggregateId() {
        return transactionId.toString();
    }
}
