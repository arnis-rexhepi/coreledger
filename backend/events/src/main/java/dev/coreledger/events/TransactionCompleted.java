package dev.coreledger.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Money finished moving. Amounts are decimal strings (for example "125.50") so no consumer
 * ever parses money into a floating point number by accident. For a currency exchange,
 * {@code receivedAmount} and {@code receivedCurrency} say what arrived in the other account;
 * for every other transaction they are null. {@code origin} says which bank account was on the
 * other side of a deposit or withdrawal ("CASH" or "CARD"); it is null for everything else and in
 * older events.
 */
public record TransactionCompleted(
        UUID transactionId,
        String transactionType,
        String amount,
        String currency,
        Party source,
        Party destination,
        String description,
        Instant completedAt,
        String receivedAmount,
        String receivedCurrency,
        String origin)
        implements LedgerEvent {

    @Override
    public String aggregateId() {
        return transactionId.toString();
    }

    /** One side of the transaction. Null for the bank's side of a deposit or withdrawal. */
    public record Party(UUID accountId, String accountNumber, UUID customerId) {}
}
