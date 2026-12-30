package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.common.money.MoneyDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Request and response bodies for money endpoints. */
public final class TransactionDtos {

    private TransactionDtos() {}

    public record DepositRequest(
            @NotNull UUID accountId,

            @NotBlank @Size(max = 20) @Schema(example = "250.00")
            String amount,

            @Size(max = 140) @Nullable String description) {}

    public record WithdrawalRequest(
            @NotNull UUID accountId,

            @NotBlank @Size(max = 20) @Schema(example = "80.00")
            String amount,

            @Size(max = 140) @Nullable String description) {}

    public record TransferRequest(
            @NotNull UUID sourceAccountId,

            @NotBlank @Size(max = 40) @Schema(example = "CL68 4402 1937 5520 8814")
            String destinationAccountNumber,

            @NotBlank @Size(max = 20) @Schema(example = "42.50")
            String amount,

            @Size(max = 140) @Nullable String description) {}

    public record ExchangeRequest(
            @NotNull UUID sourceAccountId,
            @NotNull UUID destinationAccountId,

            @NotBlank @Size(max = 20) @Schema(example = "100.00")
            String amount) {}

    public record ReviewRequest(@Size(max = 500) @Nullable String note) {}

    /**
     * One side of a transaction. For the bank's own accounts only {@code label} is set (e.g. "Cash").
     * For customer accounts, {@code label} is the account's name, shown only when both sides belong
     * to the same customer.
     */
    public record PartyDto(
            @Nullable UUID accountId,
            @Nullable String accountNumber,
            @Nullable String holderName,
            @Nullable String label) {}

    /** A transaction with both sides resolved to names and account numbers. */
    public record TransactionDto(
            UUID id,
            TransactionType type,
            TransactionStatus status,
            MoneyDto amount,
            @Nullable MoneyDto counterAmount,
            @Nullable String exchangeRate,
            PartyDto source,
            PartyDto destination,
            @Nullable String description,
            @Nullable String flagReason,
            @Nullable String reviewNote,
            Instant createdAt,
            @Nullable Instant completedAt,
            @Nullable Instant reviewedAt) {}

    /** One line of an account's history, seen from that account: money in is positive, money out negative. */
    public record ActivityDto(
            Long entryId,
            UUID transactionId,
            TransactionType type,
            TransactionStatus status,
            MoneyDto amount,
            MoneyDto balanceAfter,
            @Nullable String description,
            PartyDto counterparty,
            @Nullable String flagReason,
            Instant createdAt) {}

    /** End-of-day balance, for the account chart. */
    public record BalancePoint(String date, MoneyDto balance) {}
}
