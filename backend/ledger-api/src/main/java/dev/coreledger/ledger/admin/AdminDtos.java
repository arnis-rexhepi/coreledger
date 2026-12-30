package dev.coreledger.ledger.admin;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.reconciliation.ReconciliationReport;
import dev.coreledger.ledger.user.UserDto;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Response bodies for the staff screens. */
public final class AdminDtos {

    private AdminDtos() {}

    /** Numbers for the staff dashboard. */
    public record Overview(
            long customers,
            long customerAccounts,
            long pendingReviews,
            long unpublishedEvents,
            long activeSchedules,
            List<MoneyDto> customerDeposits,
            @Nullable ReconciliationReport lastReconciliation) {}

    /** A customer with all their accounts. */
    public record CustomerDetail(UserDto customer, List<AccountDto> accounts) {}

    /** One row of the outbox monitor. */
    public record OutboxEventDto(
            UUID id,
            String eventType,
            String topic,
            String aggregateType,
            String aggregateId,
            Instant createdAt,
            @Nullable Instant publishedAt,
            int attempts,
            @Nullable String lastError,
            String payload) {}
}
