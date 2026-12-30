package dev.coreledger.ledger.topup;

import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One card payment into an account. Written before the customer goes to the payment page. */
@Entity
@Table(name = "card_top_ups")
public class CardTopUp extends BaseEntity {

    @Column(nullable = false)
    private UUID customerId;

    @Column(nullable = false)
    private UUID accountId;

    @Column(nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, columnDefinition = "char(3)")
    private String currency;

    private String stripeSessionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CardTopUpStatus status;

    private UUID transactionId;

    private String failureReason;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant completedAt;

    protected CardTopUp() {}

    public static CardTopUp start(UUID customerId, UUID accountId, Money amount, Instant now) {
        CardTopUp topUp = new CardTopUp();
        topUp.customerId = customerId;
        topUp.accountId = accountId;
        topUp.amountMinor = amount.minorUnits();
        topUp.currency = amount.currencyCode();
        topUp.status = CardTopUpStatus.PENDING;
        topUp.createdAt = now;
        return topUp;
    }

    public void attachCheckout(String sessionId) {
        this.stripeSessionId = sessionId;
    }

    public void complete(UUID transactionId, Instant now) {
        this.status = CardTopUpStatus.COMPLETED;
        this.transactionId = transactionId;
        this.completedAt = now;
    }

    public void fail(String reason, Instant now) {
        this.status = CardTopUpStatus.FAILED;
        this.failureReason = reason;
        this.completedAt = now;
    }

    public boolean isPending() {
        return status == CardTopUpStatus.PENDING;
    }

    public Money amount() {
        return Money.ofMinor(amountMinor, currency);
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public String getStripeSessionId() {
        return stripeSessionId;
    }

    public CardTopUpStatus getStatus() {
        return status;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
