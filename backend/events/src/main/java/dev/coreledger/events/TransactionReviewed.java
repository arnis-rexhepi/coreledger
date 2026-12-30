package dev.coreledger.events;

import java.time.Instant;
import java.util.UUID;

/** Staff approved or rejected a held transaction. */
public record TransactionReviewed(
        UUID transactionId,
        String decision,
        String amount,
        String currency,
        UUID customerId,
        String note,
        Instant reviewedAt)
        implements LedgerEvent {

    @Override
    public String aggregateId() {
        return transactionId.toString();
    }
}
