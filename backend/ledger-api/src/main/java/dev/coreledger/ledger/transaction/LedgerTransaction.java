package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One business operation, like "Ana sends Ben 50 EUR". The actual money movement is recorded
 * as balanced {@link LedgerEntry} rows; this row holds the who, why and current status.
 *
 * <p>Both sides are always set: for a deposit the source is the bank's CASH account,
 * for a withdrawal the destination is.
 */
@Entity
@Table(name = "transactions")
public class LedgerTransaction extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionStatus status;

    @Column(nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, columnDefinition = "char(3)")
    private String currency;

    private UUID sourceAccountId;

    private UUID destinationAccountId;

    private Long counterAmountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(columnDefinition = "char(3)")
    private String counterCurrency;

    private BigDecimal exchangeRate;

    private String description;

    private UUID initiatedBy;

    private String flagReason;

    private String reviewNote;

    private UUID reviewedBy;

    private Instant reviewedAt;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant completedAt;

    protected LedgerTransaction() {}

    /** Starts a new transaction. It becomes COMPLETED or PENDING_REVIEW once its entries are posted. */
    public static LedgerTransaction start(
            TransactionType type,
            Money amount,
            UUID sourceAccountId,
            UUID destinationAccountId,
            String description,
            UUID initiatedBy,
            Instant now) {
        LedgerTransaction transaction = new LedgerTransaction();
        transaction.type = type;
        transaction.status = TransactionStatus.COMPLETED;
        transaction.amountMinor = amount.minorUnits();
        transaction.currency = amount.currencyCode();
        transaction.sourceAccountId = sourceAccountId;
        transaction.destinationAccountId = destinationAccountId;
        transaction.description = description == null || description.isBlank() ? null : description.trim();
        transaction.initiatedBy = initiatedBy;
        transaction.createdAt = now;
        return transaction;
    }

    /** Stores what the other side received in a currency exchange. */
    public void recordExchange(Money counterAmount, BigDecimal rate) {
        this.counterAmountMinor = counterAmount.minorUnits();
        this.counterCurrency = counterAmount.currencyCode();
        this.exchangeRate = rate;
    }

    public void complete(Instant now) {
        this.status = TransactionStatus.COMPLETED;
        this.completedAt = now;
    }

    public void hold(String reason) {
        this.status = TransactionStatus.PENDING_REVIEW;
        this.flagReason = reason;
    }

    public void approve(UUID reviewer, String note, Instant now) {
        requirePending();
        this.status = TransactionStatus.COMPLETED;
        this.reviewedBy = reviewer;
        this.reviewNote = note;
        this.reviewedAt = now;
        this.completedAt = now;
    }

    public void reject(UUID reviewer, String note, Instant now) {
        requirePending();
        this.status = TransactionStatus.REJECTED;
        this.reviewedBy = reviewer;
        this.reviewNote = note;
        this.reviewedAt = now;
    }

    public void requirePending() {
        if (status != TransactionStatus.PENDING_REVIEW) {
            throw new ApiException(ErrorCode.TRANSACTION_NOT_PENDING, "This transaction was already reviewed");
        }
    }

    public Money amount() {
        return Money.ofMinor(amountMinor, currency);
    }

    public TransactionType getType() {
        return type;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public UUID getSourceAccountId() {
        return sourceAccountId;
    }

    public UUID getDestinationAccountId() {
        return destinationAccountId;
    }

    public Long getCounterAmountMinor() {
        return counterAmountMinor;
    }

    public String getCounterCurrency() {
        return counterCurrency;
    }

    public BigDecimal getExchangeRate() {
        return exchangeRate;
    }

    public String getDescription() {
        return description;
    }

    public UUID getInitiatedBy() {
        return initiatedBy;
    }

    public String getFlagReason() {
        return flagReason;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public UUID getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
