package dev.coreledger.ledger.schedule;

import dev.coreledger.ledger.common.money.MoneyDto;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A scheduled transfer as shown to its owner. */
public record ScheduledTransferDto(
        UUID id,
        UUID sourceAccountId,
        String sourceAccountNumber,
        String destinationAccountNumber,
        @Nullable String destinationHolderName,
        MoneyDto amount,
        @Nullable String description,
        Frequency frequency,
        LocalDate startDate,
        @Nullable LocalDate endDate,
        @Nullable LocalDate nextRunDate,
        int occurrencesHandled,
        ScheduleStatus status,
        @Nullable Instant lastRunAt,
        @Nullable UUID lastTransactionId,
        @Nullable String lastFailureReason,
        Instant createdAt) {}
