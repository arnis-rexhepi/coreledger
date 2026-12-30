package dev.coreledger.ledger.transaction;

import java.time.Instant;
import java.util.UUID;

/** A ledger entry together with the transaction it belongs to. */
public record ActivityRow(
        Long entryId,
        UUID transactionId,
        TransactionType type,
        TransactionStatus status,
        long amountMinor,
        long balanceAfterMinor,
        String currency,
        String description,
        UUID sourceAccountId,
        UUID destinationAccountId,
        String flagReason,
        Instant createdAt) {}
