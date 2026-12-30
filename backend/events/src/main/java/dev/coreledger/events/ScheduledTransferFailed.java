package dev.coreledger.events;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A scheduled or recurring transfer could not run (for example, not enough money). */
public record ScheduledTransferFailed(
        UUID scheduledTransferId,
        UUID customerId,
        String amount,
        String currency,
        LocalDate runDate,
        String reason,
        Instant failedAt)
        implements LedgerEvent {

    @Override
    public String aggregateId() {
        return scheduledTransferId.toString();
    }
}
