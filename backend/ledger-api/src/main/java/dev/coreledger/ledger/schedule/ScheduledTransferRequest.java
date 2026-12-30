package dev.coreledger.ledger.schedule;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Body for creating a scheduled or recurring transfer. */
public record ScheduledTransferRequest(
        @NotNull UUID sourceAccountId,
        @NotBlank @Size(max = 40) String destinationAccountNumber,
        @NotBlank @Size(max = 20) String amount,
        @Size(max = 140) @Nullable String description,
        @NotNull Frequency frequency,
        @NotNull LocalDate startDate,
        @Nullable LocalDate endDate) {}
