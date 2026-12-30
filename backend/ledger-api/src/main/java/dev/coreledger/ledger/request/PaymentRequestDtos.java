package dev.coreledger.ledger.request;

import dev.coreledger.ledger.common.money.MoneyDto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Requests and responses for "pay me" links. */
public final class PaymentRequestDtos {

    private PaymentRequestDtos() {}

    /** How a request looks to the people involved. EXPIRED is worked out from the expiry time. */
    public enum Status {
        OPEN,
        PAID,
        CANCELLED,
        EXPIRED
    }

    public record CreatePaymentRequest(
            @NotNull UUID accountId,
            @NotBlank @Size(max = 20) String amount,
            @Nullable @Size(max = 140) String note) {}

    public record PayPaymentRequest(@NotNull UUID sourceAccountId) {}

    /** A request as its owner sees it. */
    public record PaymentRequestDto(
            UUID id,
            String code,
            UUID accountId,
            String accountName,
            String accountNumber,
            MoneyDto amount,
            @Nullable String note,
            Status status,
            @Nullable String paidByName,
            @Nullable UUID transactionId,
            Instant createdAt,
            Instant expiresAt,
            @Nullable Instant closedAt) {}

    /**
     * What anyone with the link sees: who is asking, how much and why. The account number and the
     * requester's full name stay hidden, so a shared link gives away as little as possible.
     */
    public record PublicPaymentRequestDto(
            String code,
            String requesterName,
            MoneyDto amount,
            @Nullable String note,
            Status status,
            Instant expiresAt) {}
}
