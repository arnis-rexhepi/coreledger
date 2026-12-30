package dev.coreledger.ledger.account;

import dev.coreledger.ledger.common.money.MoneyDto;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An account as shown to its owner or to staff. */
public record AccountDto(
        UUID id,
        String accountNumber,
        String name,
        String currency,
        AccountStatus status,
        @Nullable String statusReason,
        MoneyDto balance,
        MoneyDto dailyLimit,
        MoneyDto availableToday,
        @Nullable UUID customerId,
        Instant createdAt) {

    static AccountDto of(Account account, long spentTodayMinor) {
        long available = Math.max(0, account.getDailyLimitMinor() - spentTodayMinor);
        return new AccountDto(
                account.getId(),
                account.getAccountNumber(),
                account.getName(),
                account.getCurrency(),
                account.getStatus(),
                account.getStatusReason(),
                MoneyDto.ofMinor(account.getBalanceMinor(), account.getCurrency()),
                MoneyDto.ofMinor(account.getDailyLimitMinor(), account.getCurrency()),
                MoneyDto.ofMinor(Math.min(available, account.getBalanceMinor()), account.getCurrency()),
                account.getCustomerId(),
                account.getCreatedAt());
    }
}
