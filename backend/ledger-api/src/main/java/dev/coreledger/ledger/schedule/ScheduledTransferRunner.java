package dev.coreledger.ledger.schedule;

import dev.coreledger.events.ScheduledTransferFailed;
import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.idempotency.IdempotencyService.IdempotentResult;
import dev.coreledger.ledger.outbox.OutboxWriter;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.transaction.Commands;
import dev.coreledger.ledger.transaction.TransactionService;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs scheduled transfers that are due.
 *
 * <p>Each occurrence is handled in its own database transaction: lock the schedule, check it is
 * still due, make the transfer, move the schedule to its next date, commit. If the transfer is
 * refused (for example, not enough money), that transaction rolls back and a second one records
 * the failure and skips to the next date. The idempotency key is per occurrence, so even a retry
 * after a crash can't pay twice.
 */
@Component
public class ScheduledTransferRunner {

    private static final Logger log = LoggerFactory.getLogger(ScheduledTransferRunner.class);

    /** Safety stop so one tick can't loop forever if something keeps failing. */
    private static final int MAX_PER_TICK = 500;

    private final ScheduledTransferRepository schedules;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final TransactionService transactionService;
    private final OutboxWriter outbox;
    private final AuditService audit;
    private final TransactionTemplate transactionTemplate;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public ScheduledTransferRunner(
            ScheduledTransferRepository schedules,
            AccountRepository accounts,
            UserRepository users,
            TransactionService transactionService,
            OutboxWriter outbox,
            AuditService audit,
            TransactionTemplate transactionTemplate,
            CoreLedgerProperties properties,
            Clock clock) {
        this.schedules = schedules;
        this.accounts = accounts;
        this.users = users;
        this.transactionService = transactionService;
        this.outbox = outbox;
        this.audit = audit;
        this.transactionTemplate = transactionTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(cron = "${coreledger.schedules.cron:0 * * * * *}")
    public void scheduledRun() {
        runDue();
    }

    /** Runs every due occurrence. Returns how many were handled (paid or failed). */
    public int runDue() {
        LocalDate today = LocalDate.now(clock.withZone(properties.bankZone()));
        int handled = 0;
        while (handled < MAX_PER_TICK) {
            Optional<UUID> next = Optional.ofNullable(transactionTemplate.execute(_ -> schedules.findNextDueId(today)))
                    .flatMap(id -> id);
            if (next.isEmpty()) {
                return handled;
            }
            UUID scheduleId = next.get();
            try {
                transactionTemplate.executeWithoutResult(_ -> runOccurrence(scheduleId, today));
            } catch (ApiException refused) {
                transactionTemplate.executeWithoutResult(_ -> recordFailure(scheduleId, today, refused));
            }
            handled++;
        }
        log.warn("Stopped after {} scheduled transfers in one run; the rest run on the next tick", MAX_PER_TICK);
        return handled;
    }

    private void runOccurrence(UUID scheduleId, LocalDate today) {
        ScheduledTransfer schedule = schedules.findForUpdate(scheduleId).orElseThrow();
        if (!isDue(schedule, today)) {
            return;
        }
        Account destination =
                accounts.findById(schedule.getDestinationAccountId()).orElseThrow();
        AuthenticatedUser owner = users.findById(schedule.getCustomerId())
                .map(user -> new AuthenticatedUser(user.getId(), user.getEmail(), Role.CUSTOMER))
                .orElseThrow();

        IdempotentResult result = transactionService.transfer(
                owner,
                new Commands.Transfer(
                        schedule.getSourceAccountId(),
                        destination.getAccountNumber(),
                        schedule.amount().toPlainString(),
                        schedule.getDescription() == null ? "Scheduled transfer" : schedule.getDescription(),
                        schedule.idempotencyKey()));
        schedule.recordRun(result.transaction().getId(), clock.instant());
        audit.record(
                AuditAction.SCHEDULED_TRANSFER_EXECUTED,
                "SCHEDULED_TRANSFER",
                schedule.getId(),
                Map.of(
                        "transactionId",
                        result.transaction().getId(),
                        "amount",
                        schedule.amount().toString()));
    }

    private void recordFailure(UUID scheduleId, LocalDate today, ApiException refused) {
        ScheduledTransfer schedule = schedules.findForUpdate(scheduleId).orElseThrow();
        if (!isDue(schedule, today)) {
            return;
        }
        LocalDate runDate = schedule.getNextRunDate();
        schedule.recordFailure(refused.getMessage(), clock.instant());
        outbox.append(new ScheduledTransferFailed(
                schedule.getId(),
                schedule.getCustomerId(),
                schedule.amount().toPlainString(),
                schedule.getCurrency(),
                runDate,
                refused.getMessage(),
                clock.instant()));
        audit.record(
                AuditAction.SCHEDULED_TRANSFER_FAILED,
                "SCHEDULED_TRANSFER",
                schedule.getId(),
                Map.of("reason", refused.getMessage(), "code", refused.code().name()));
        log.info("Scheduled transfer {} failed: {}", scheduleId, refused.getMessage());
    }

    // Another worker may have handled it between our lookup and our lock.
    private static boolean isDue(ScheduledTransfer schedule, LocalDate today) {
        return schedule.getStatus() == ScheduleStatus.ACTIVE
                && schedule.getNextRunDate() != null
                && !schedule.getNextRunDate().isAfter(today);
    }
}
