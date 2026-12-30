package dev.coreledger.ledger.request;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A customer asking to be paid a set amount, shared as a link that any other customer can pay once. */
@Entity
@Table(name = "payment_requests")
public class PaymentRequest extends BaseEntity {

    /** How long a link can be paid before it expires. */
    public static final Duration LIFETIME = Duration.ofDays(14);

    private static final SecureRandom RANDOM = new SecureRandom();

    @Column(nullable = false, unique = true)
    private String code;

    @Column(nullable = false)
    private UUID requesterId;

    @Column(nullable = false)
    private UUID accountId;

    @Column(nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, columnDefinition = "char(3)")
    private String currency;

    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentRequestStatus status;

    private UUID paidBy;

    private UUID transactionId;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant closedAt;

    protected PaymentRequest() {}

    public static PaymentRequest create(UUID requesterId, UUID accountId, Money amount, String note, Instant now) {
        PaymentRequest request = new PaymentRequest();
        request.code = newCode();
        request.requesterId = requesterId;
        request.accountId = accountId;
        request.amountMinor = amount.minorUnits();
        request.currency = amount.currencyCode();
        request.note = note == null || note.isBlank() ? null : note.trim();
        request.status = PaymentRequestStatus.OPEN;
        request.createdAt = now;
        request.expiresAt = now.plus(LIFETIME);
        return request;
    }

    /** 128 random bits, URL-safe. Anyone with the link can see the request, so it must not be guessable. */
    static String newCode() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public boolean isExpired(Instant now) {
        return status == PaymentRequestStatus.OPEN && !now.isBefore(expiresAt);
    }

    /** Fails unless the link can still be paid. */
    public void requirePayable(Instant now) {
        if (status != PaymentRequestStatus.OPEN || isExpired(now)) {
            throw new ApiException(ErrorCode.PAYMENT_REQUEST_CLOSED, "This payment request can no longer be paid");
        }
    }

    public void markPaid(UUID payerId, UUID paymentId, Instant now) {
        requirePayable(now);
        status = PaymentRequestStatus.PAID;
        paidBy = payerId;
        transactionId = paymentId;
        closedAt = now;
    }

    public void cancel(Instant now) {
        if (status != PaymentRequestStatus.OPEN) {
            throw new ApiException(ErrorCode.PAYMENT_REQUEST_CLOSED, "This payment request is already closed");
        }
        status = PaymentRequestStatus.CANCELLED;
        closedAt = now;
    }

    public Money amount() {
        return Money.ofMinor(amountMinor, currency);
    }

    public String getCode() {
        return code;
    }

    public UUID getRequesterId() {
        return requesterId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getNote() {
        return note;
    }

    public PaymentRequestStatus getStatus() {
        return status;
    }

    public UUID getPaidBy() {
        return paidBy;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
