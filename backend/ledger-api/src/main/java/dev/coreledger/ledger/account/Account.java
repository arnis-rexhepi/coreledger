package dev.coreledger.ledger.account;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A bank account in one currency. {@code balanceMinor} is a cached total of the account's ledger
 * entries; it is only ever changed by {@link #applyEntry} while the row is locked.
 */
@Entity
@Table(name = "accounts")
public class Account extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String accountNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountKind kind;

    @Enumerated(EnumType.STRING)
    private SystemRole systemRole;

    private UUID customerId;

    @Column(nullable = false)
    private String name;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, columnDefinition = "char(3)")
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status;

    @Column(nullable = false)
    private long balanceMinor;

    @Column(nullable = false)
    private long dailyLimitMinor;

    private String statusReason;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Account() {}

    /** Opens a new, empty customer account. */
    public static Account openForCustomer(
            UUID customerId, String name, String currency, long dailyLimitMinor, Instant now) {
        Account account = new Account();
        account.accountNumber = AccountNumbers.generate();
        account.kind = AccountKind.CUSTOMER;
        account.customerId = customerId;
        account.name = name;
        account.currency = currency;
        account.status = AccountStatus.ACTIVE;
        account.dailyLimitMinor = dailyLimitMinor;
        account.createdAt = now;
        account.updatedAt = now;
        return account;
    }

    /**
     * Adds a ledger entry's amount to the balance (negative amounts take money out).
     * Customer accounts may never go below zero.
     */
    public void applyEntry(long amountMinor, Instant now) {
        long newBalance = Math.addExact(balanceMinor, amountMinor);
        if (kind == AccountKind.CUSTOMER && newBalance < 0) {
            throw new ApiException(
                    ErrorCode.INSUFFICIENT_FUNDS,
                    "Not enough money in account " + AccountNumbers.format(accountNumber),
                    Map.of("accountId", getId()));
        }
        balanceMinor = newBalance;
        updatedAt = now;
    }

    /** Throws unless the account can send or receive money. */
    public void requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new ApiException(
                    ErrorCode.ACCOUNT_NOT_ACTIVE,
                    "Account %s is %s"
                            .formatted(
                                    AccountNumbers.format(accountNumber),
                                    status.name().toLowerCase()),
                    Map.of("accountId", getId(), "status", status));
        }
    }

    public void requireCurrency(String expected) {
        if (!currency.equals(expected)) {
            throw new ApiException(
                    ErrorCode.CURRENCY_MISMATCH,
                    "Account %s holds %s, not %s".formatted(AccountNumbers.format(accountNumber), currency, expected));
        }
    }

    public void freeze(String reason, Instant now) {
        requireNotClosed();
        status = AccountStatus.FROZEN;
        statusReason = reason;
        updatedAt = now;
    }

    public void unfreeze(Instant now) {
        requireNotClosed();
        status = AccountStatus.ACTIVE;
        statusReason = null;
        updatedAt = now;
    }

    public void close(String reason, Instant now) {
        requireNotClosed();
        if (balanceMinor != 0) {
            throw new ApiException(ErrorCode.ACCOUNT_NOT_EMPTY, "Move the remaining balance out before closing");
        }
        status = AccountStatus.CLOSED;
        statusReason = reason;
        updatedAt = now;
    }

    public void changeDailyLimit(long newLimitMinor, Instant now) {
        dailyLimitMinor = newLimitMinor;
        updatedAt = now;
    }

    public boolean isOwnedBy(UUID userId) {
        return kind == AccountKind.CUSTOMER && customerId.equals(userId);
    }

    private void requireNotClosed() {
        if (status == AccountStatus.CLOSED) {
            throw new ApiException(ErrorCode.ACCOUNT_NOT_ACTIVE, "Account is closed");
        }
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public AccountKind getKind() {
        return kind;
    }

    public SystemRole getSystemRole() {
        return systemRole;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getName() {
        return name;
    }

    public String getCurrency() {
        return currency;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public long getBalanceMinor() {
        return balanceMinor;
    }

    public long getDailyLimitMinor() {
        return dailyLimitMinor;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
