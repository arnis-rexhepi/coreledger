package dev.coreledger.ledger.schedule;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountKind;
import dev.coreledger.ledger.account.AccountNumbers;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.account.AccountStatus;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creating, listing and cancelling a customer's scheduled transfers. */
@Service
public class ScheduledTransferService {

    private final ScheduledTransferRepository schedules;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final AuditService audit;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public ScheduledTransferService(
            ScheduledTransferRepository schedules,
            AccountRepository accounts,
            UserRepository users,
            AuditService audit,
            CoreLedgerProperties properties,
            Clock clock) {
        this.schedules = schedules;
        this.accounts = accounts;
        this.users = users;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
    }

    /** Sets up a new scheduled transfer. The checks here are repeated when it runs, since things can change. */
    @Transactional
    public ScheduledTransferDto create(AuthenticatedUser actor, ScheduledTransferRequest request) {
        Account source = accounts.findById(request.sourceAccountId())
                .filter(account -> account.isOwnedBy(actor.id()))
                .orElseThrow(() -> ApiException.notFound("Account"));
        Account destination = AccountNumbers.normalize(request.destinationAccountNumber())
                .flatMap(accounts::findByAccountNumber)
                .filter(account -> account.getKind() == AccountKind.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound("Destination account"));
        if (source.getId().equals(destination.getId())) {
            throw new ApiException(ErrorCode.SAME_ACCOUNT, "Pick a different account to send money to");
        }
        if (source.getStatus() != AccountStatus.ACTIVE || destination.getStatus() != AccountStatus.ACTIVE) {
            throw new ApiException(ErrorCode.ACCOUNT_NOT_ACTIVE, "Both accounts must be active");
        }
        destination.requireCurrency(source.getCurrency());
        LocalDate today = LocalDate.now(clock.withZone(properties.bankZone()));
        if (request.startDate().isBefore(today)) {
            throw new ApiException(ErrorCode.INVALID_SCHEDULE, "The first run can't be in the past");
        }
        if (request.startDate().isAfter(today.plusYears(1))) {
            throw new ApiException(ErrorCode.INVALID_SCHEDULE, "The first run must be within a year");
        }
        Money amount = Money.parsePositive(request.amount(), Currency.getInstance(source.getCurrency()));

        ScheduledTransfer schedule = ScheduledTransfer.create(
                actor.id(),
                source.getId(),
                destination.getId(),
                amount,
                request.description(),
                request.frequency(),
                request.startDate(),
                request.endDate(),
                clock.instant());
        schedules.save(schedule);
        audit.record(
                AuditAction.SCHEDULED_TRANSFER_CREATED,
                "SCHEDULED_TRANSFER",
                schedule.getId(),
                Map.of(
                        "amount", amount.toString(),
                        "frequency", request.frequency().name(),
                        "startDate", request.startDate().toString(),
                        "destinationAccount", destination.getAccountNumber()));
        return toDtos(List.of(schedule)).getFirst();
    }

    @Transactional(readOnly = true)
    public List<ScheduledTransferDto> list(AuthenticatedUser actor) {
        return toDtos(schedules.findByCustomerIdOrderByCreatedAtDesc(actor.id()));
    }

    @Transactional
    public ScheduledTransferDto cancel(AuthenticatedUser actor, UUID scheduleId) {
        ScheduledTransfer schedule = schedules
                .findForUpdate(scheduleId)
                .filter(s -> s.getCustomerId().equals(actor.id()))
                .orElseThrow(() -> ApiException.notFound("Scheduled transfer"));
        schedule.cancel(clock.instant());
        audit.record(AuditAction.SCHEDULED_TRANSFER_CANCELLED, "SCHEDULED_TRANSFER", schedule.getId(), Map.of());
        return toDtos(List.of(schedule)).getFirst();
    }

    private List<ScheduledTransferDto> toDtos(List<ScheduledTransfer> list) {
        Set<UUID> accountIds = list.stream()
                .flatMap(s -> Stream.of(s.getSourceAccountId(), s.getDestinationAccountId()))
                .collect(Collectors.toSet());
        Map<UUID, Account> accountsById = accounts.findAllById(accountIds).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
        Set<UUID> ownerIds =
                accountsById.values().stream().map(Account::getCustomerId).collect(Collectors.toSet());
        Map<UUID, String> names =
                users.findAllById(ownerIds).stream().collect(Collectors.toMap(User::getId, User::getFullName));

        return list.stream()
                .map(s -> {
                    Account source = accountsById.get(s.getSourceAccountId());
                    Account destination = accountsById.get(s.getDestinationAccountId());
                    return new ScheduledTransferDto(
                            s.getId(),
                            s.getSourceAccountId(),
                            source.getAccountNumber(),
                            destination.getAccountNumber(),
                            names.getOrDefault(destination.getCustomerId(), ""),
                            dev.coreledger.ledger.common.money.MoneyDto.of(s.amount()),
                            s.getDescription(),
                            s.getFrequency(),
                            s.getStartDate(),
                            s.getEndDate(),
                            s.getNextRunDate(),
                            s.getOccurrencesHandled(),
                            s.getStatus(),
                            s.getLastRunAt(),
                            s.getLastTransactionId(),
                            s.getLastFailureReason(),
                            s.getCreatedAt());
                })
                .toList();
    }
}
