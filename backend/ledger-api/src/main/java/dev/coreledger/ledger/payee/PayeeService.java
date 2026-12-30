package dev.coreledger.ledger.payee;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountKind;
import dev.coreledger.ledger.account.AccountNumbers;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.account.AccountStatus;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.payee.PayeeDtos.CreatePayeeRequest;
import dev.coreledger.ledger.payee.PayeeDtos.PayeeDto;
import dev.coreledger.ledger.payee.PayeeDtos.RecentRecipientDto;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A customer's saved contacts, and the people they paid recently, for quicker payments. */
@Service
public class PayeeService {

    /** Plenty for one person, and keeps the list quick to load. */
    static final int MAX_PAYEES = 50;

    private static final int RECENT_LIMIT = 6;

    private final PayeeRepository payees;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final AuditService audit;
    private final JdbcClient jdbc;
    private final Clock clock;

    public PayeeService(
            PayeeRepository payees,
            AccountRepository accounts,
            UserRepository users,
            AuditService audit,
            JdbcClient jdbc,
            Clock clock) {
        this.payees = payees;
        this.accounts = accounts;
        this.users = users;
        this.audit = audit;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** The customer's saved contacts, sorted by nickname. */
    @Transactional(readOnly = true)
    public List<PayeeDto> list(AuthenticatedUser actor) {
        requireCustomer(actor);
        List<Payee> saved = payees.findByCustomerIdOrderByNicknameAsc(actor.id());
        Map<UUID, Account> accountsById =
                accounts.findAllById(saved.stream().map(Payee::getAccountId).toList()).stream()
                        .collect(Collectors.toMap(Account::getId, Function.identity()));
        Map<UUID, User> holders =
                users
                        .findAllById(accountsById.values().stream()
                                .map(Account::getCustomerId)
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));
        return saved.stream()
                .map(payee -> {
                    Account account = accountsById.get(payee.getAccountId());
                    User holder = holders.get(account.getCustomerId());
                    return new PayeeDto(
                            payee.getId(),
                            payee.getNickname(),
                            account.getAccountNumber(),
                            AccountService.shortenName(holder == null ? "" : holder.getFullName()),
                            account.getCurrency(),
                            account.getStatus() == AccountStatus.ACTIVE,
                            payee.getCreatedAt());
                })
                .toList();
    }

    /** People the customer sent money to recently and hasn't saved, most recent first. */
    @Transactional(readOnly = true)
    public List<RecentRecipientDto> recent(AuthenticatedUser actor) {
        requireCustomer(actor);
        return jdbc.sql("""
                        select destination.account_number, destination.currency, destination.status,
                               holder.full_name, max(t.created_at) as last_paid_at
                        from transactions t
                        join accounts source on source.id = t.source_account_id
                        join accounts destination on destination.id = t.destination_account_id
                        join users holder on holder.id = destination.customer_id
                        where t.type = 'TRANSFER'
                          and t.status <> 'REJECTED'
                          and source.customer_id = :me
                          and destination.kind = 'CUSTOMER'
                          and destination.customer_id <> :me
                          and not exists (
                              select 1 from payees p where p.customer_id = :me and p.account_id = destination.id)
                        group by destination.id, destination.account_number, destination.currency,
                                 destination.status, holder.full_name
                        order by last_paid_at desc
                        limit :limit
                        """)
                .param("me", actor.id())
                .param("limit", RECENT_LIMIT)
                .query((row, _) -> new RecentRecipientDto(
                        row.getString("account_number"),
                        AccountService.shortenName(row.getString("full_name")),
                        row.getString("currency"),
                        AccountStatus.ACTIVE.name().equals(row.getString("status")),
                        row.getTimestamp("last_paid_at").toInstant()))
                .list();
    }

    /** Saves another customer's account under a nickname. */
    @Transactional
    public PayeeDto create(AuthenticatedUser actor, CreatePayeeRequest request) {
        requireCustomer(actor);
        Account account = AccountNumbers.normalize(request.accountNumber())
                .flatMap(accounts::findByAccountNumber)
                .filter(found -> found.getKind() == AccountKind.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound("Account"));
        if (account.isOwnedBy(actor.id())) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Your own accounts are always listed, so they don't need saving");
        }
        if (payees.existsByCustomerIdAndAccountId(actor.id(), account.getId())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "This account is already in your contacts");
        }
        if (payees.countByCustomerId(actor.id()) >= MAX_PAYEES) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "You can save up to 50 contacts");
        }
        Instant now = clock.instant();
        Payee payee = payees.save(new Payee(actor.id(), account.getId(), request.nickname(), now));
        audit.record(
                AuditAction.PAYEE_SAVED, "PAYEE", payee.getId(), Map.of("accountNumber", account.getAccountNumber()));
        String holder =
                users.findById(account.getCustomerId()).map(User::getFullName).orElse("");
        return new PayeeDto(
                payee.getId(),
                payee.getNickname(),
                account.getAccountNumber(),
                AccountService.shortenName(holder),
                account.getCurrency(),
                account.getStatus() == AccountStatus.ACTIVE,
                payee.getCreatedAt());
    }

    /** Removes a saved contact. Other customers' contacts answer 404. */
    @Transactional
    public void delete(AuthenticatedUser actor, UUID payeeId) {
        requireCustomer(actor);
        Payee payee =
                payees.findByIdAndCustomerId(payeeId, actor.id()).orElseThrow(() -> ApiException.notFound("Contact"));
        payees.delete(payee);
        audit.record(AuditAction.PAYEE_REMOVED, "PAYEE", payee.getId(), Map.of());
    }

    private static void requireCustomer(AuthenticatedUser actor) {
        if (actor.isStaff()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Contacts are for customers");
        }
    }
}
