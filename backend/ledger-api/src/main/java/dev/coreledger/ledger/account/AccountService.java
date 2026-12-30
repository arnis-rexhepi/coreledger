package dev.coreledger.ledger.account;

import dev.coreledger.events.AccountOpened;
import dev.coreledger.events.AccountStatusChanged;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.CurrencyCatalog;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.outbox.OutboxWriter;
import dev.coreledger.ledger.risk.RiskService;
import dev.coreledger.ledger.schedule.ScheduledTransferRepository;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.transaction.TransactionRepository;
import dev.coreledger.ledger.transaction.TransactionStatus;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Opening accounts, reading them, and staff actions like freezing or closing. */
@Service
public class AccountService {

    /** Keeps a single customer from creating thousands of accounts. */
    static final int MAX_ACCOUNTS_PER_CUSTOMER = 10;

    private final AccountRepository accounts;
    private final AccountLocker locker;
    private final UserRepository users;
    private final TransactionRepository transactions;
    private final ScheduledTransferRepository scheduledTransfers;
    private final CurrencyCatalog currencies;
    private final RiskService risk;
    private final OutboxWriter outbox;
    private final AuditService audit;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public AccountService(
            AccountRepository accounts,
            AccountLocker locker,
            UserRepository users,
            TransactionRepository transactions,
            ScheduledTransferRepository scheduledTransfers,
            CurrencyCatalog currencies,
            RiskService risk,
            OutboxWriter outbox,
            AuditService audit,
            CoreLedgerProperties properties,
            Clock clock) {
        this.accounts = accounts;
        this.locker = locker;
        this.users = users;
        this.transactions = transactions;
        this.scheduledTransfers = scheduledTransfers;
        this.currencies = currencies;
        this.risk = risk;
        this.outbox = outbox;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
    }

    /** Opens a new empty account for an existing customer (by the customer or by staff). */
    @Transactional
    public AccountDto open(UUID customerId, AccountRequests.Open request) {
        User customer = users.findById(customerId)
                .filter(user -> !user.isStaff())
                .orElseThrow(() -> ApiException.notFound("Customer"));
        Account account = createAccount(customer, request);
        audit.record(AuditAction.ACCOUNT_OPENED, "ACCOUNT", account.getId(), auditDetails(account));
        return toDto(account);
    }

    /** Opens the first account during sign-up, before the new customer has a token. */
    @Transactional(propagation = Propagation.MANDATORY)
    public AccountDto openForNewCustomer(User customer, AccountRequests.Open request) {
        Account account = createAccount(customer, request);
        audit.recordFor(customer, AuditAction.ACCOUNT_OPENED, auditDetails(account));
        return toDto(account);
    }

    private Account createAccount(User customer, AccountRequests.Open request) {
        Currency currency = currencies.require(request.currency());
        if (accounts.findByCustomerIdOrderByCreatedAtAscIdAsc(customer.getId()).size() >= MAX_ACCOUNTS_PER_CUSTOMER) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "A customer can have at most 10 accounts");
        }
        long dailyLimit = Money.fromDecimal(properties.limits().defaultDailyLimit(), currency, RoundingMode.HALF_EVEN)
                .minorUnits();
        Account account = Account.openForCustomer(
                customer.getId(), request.name().trim(), currency.getCurrencyCode(), dailyLimit, clock.instant());
        accounts.save(account);
        outbox.append(new AccountOpened(
                account.getId(),
                account.getAccountNumber(),
                customer.getId(),
                account.getName(),
                account.getCurrency(),
                account.getCreatedAt()));
        return account;
    }

    private static Map<String, Object> auditDetails(Account account) {
        return Map.of(
                "accountNumber",
                account.getAccountNumber(),
                "currency",
                account.getCurrency(),
                "name",
                account.getName());
    }

    @Transactional(readOnly = true)
    public List<AccountDto> listForCustomer(UUID customerId) {
        return accounts.findByCustomerIdOrderByCreatedAtAscIdAsc(customerId).stream()
                .map(this::toDto)
                .toList();
    }

    /** One account, if the user may see it. Customers get a 404 for accounts that aren't theirs. */
    @Transactional(readOnly = true)
    public AccountDto get(AuthenticatedUser user, UUID accountId) {
        return toDto(requireAccessible(user, accountId));
    }

    /** Loads an account the user may see, or throws 404. */
    @Transactional(readOnly = true)
    public Account requireAccessible(AuthenticatedUser user, UUID accountId) {
        return accounts.findById(accountId)
                .filter(account -> account.getKind() == AccountKind.CUSTOMER)
                .filter(account -> account.isOwnedBy(user.id()) || (user.isStaff() && staffMayOpen(user, account)))
                .orElseThrow(() -> ApiException.notFound("Account"));
    }

    // Anyone can sign in as the shared demo staff member, so it may only open demo customers' accounts.
    private boolean staffMayOpen(AuthenticatedUser staff, Account account) {
        boolean demoStaff = users.findById(staff.id()).map(User::isDemo).orElse(false);
        return !demoStaff
                || users.findById(account.getCustomerId()).map(User::isDemo).orElse(false);
    }

    /** Confirms who owns an account number before sending money to it. */
    @Transactional(readOnly = true)
    public AccountLookupDto lookup(String accountNumber) {
        Account account = AccountNumbers.normalize(accountNumber)
                .flatMap(accounts::findByAccountNumber)
                .filter(a -> a.getKind() == AccountKind.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound("Account"));
        String holder =
                users.findById(account.getCustomerId()).map(User::getFullName).orElse("");
        return new AccountLookupDto(
                account.getAccountNumber(),
                shortenName(holder),
                account.getCurrency(),
                account.getStatus() == AccountStatus.ACTIVE);
    }

    /** Freezing stops all money in and out until staff unfreeze the account. */
    @Transactional
    public AccountDto freeze(UUID accountId, String reason) {
        return changeStatus(
                accountId, AuditAction.ACCOUNT_FROZEN, reason, (account, now) -> account.freeze(reason, now));
    }

    @Transactional
    public AccountDto unfreeze(UUID accountId, String reason) {
        return changeStatus(accountId, AuditAction.ACCOUNT_UNFROZEN, reason, (account, now) -> account.unfreeze(now));
    }

    /** Closing is permanent and only allowed for an empty account with nothing pending. */
    @Transactional
    public AccountDto close(UUID accountId, String reason) {
        return changeStatus(accountId, AuditAction.ACCOUNT_CLOSED, reason, (account, now) -> {
            if (transactions.existsBySourceAccountIdAndStatus(account.getId(), TransactionStatus.PENDING_REVIEW)) {
                throw new ApiException(
                        ErrorCode.ACCOUNT_HAS_PENDING_ACTIVITY,
                        "A transaction from this account is waiting for review");
            }
            if (scheduledTransfers.existsActiveForAccount(account.getId())) {
                throw new ApiException(
                        ErrorCode.ACCOUNT_HAS_PENDING_ACTIVITY, "Cancel the account's scheduled transfers first");
            }
            account.close(reason, now);
        });
    }

    /** Sets a new daily outgoing limit. */
    @Transactional
    public AccountDto changeDailyLimit(UUID accountId, String amount) {
        Account account = lock(accountId);
        Money newLimit = Money.parsePositive(amount, Currency.getInstance(account.getCurrency()));
        Money oldLimit = Money.ofMinor(account.getDailyLimitMinor(), account.getCurrency());
        account.changeDailyLimit(newLimit.minorUnits(), clock.instant());
        audit.record(
                AuditAction.ACCOUNT_LIMIT_CHANGED,
                "ACCOUNT",
                account.getId(),
                Map.of("from", oldLimit.toString(), "to", newLimit.toString()));
        return toDto(account);
    }

    public AccountDto toDto(Account account) {
        return AccountDto.of(account, risk.spentToday(account));
    }

    private AccountDto changeStatus(UUID accountId, AuditAction action, String reason, StatusChange change) {
        // Locked like a transfer would, so a status change can't interleave with money moving.
        Account account = lock(accountId);
        AccountStatus previous = account.getStatus();
        Instant now = clock.instant();
        change.apply(account, now);
        outbox.append(new AccountStatusChanged(
                account.getId(),
                account.getAccountNumber(),
                account.getCustomerId(),
                previous.name(),
                account.getStatus().name(),
                reason,
                now));
        audit.record(
                action,
                "ACCOUNT",
                account.getId(),
                Map.of("from", previous.name(), "to", account.getStatus().name(), "reason", reason));
        return toDto(account);
    }

    private Account lock(UUID accountId) {
        Account account = locker.lockAll(List.of(accountId)).get(accountId);
        if (account.getKind() != AccountKind.CUSTOMER) {
            throw ApiException.notFound("Account");
        }
        return account;
    }

    /** "Ana Lopez Garcia" becomes "Ana L. G.". */
    public static String shortenName(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return "";
        }
        StringBuilder result = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            result.append(' ').append(Character.toUpperCase(parts[i].charAt(0))).append('.');
        }
        return result.toString();
    }

    @FunctionalInterface
    private interface StatusChange {
        void apply(Account account, Instant now);
    }
}
