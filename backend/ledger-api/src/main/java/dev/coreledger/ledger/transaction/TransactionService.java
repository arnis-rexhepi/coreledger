package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountKind;
import dev.coreledger.ledger.account.AccountLocker;
import dev.coreledger.ledger.account.AccountNumbers;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.account.SystemRole;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.exchange.ExchangeRateService;
import dev.coreledger.ledger.idempotency.IdempotencyService;
import dev.coreledger.ledger.idempotency.IdempotencyService.IdempotentResult;
import dev.coreledger.ledger.outbox.OutboxWriter;
import dev.coreledger.ledger.risk.RiskService;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.user.User;
import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves money. Every public method runs as one database transaction that:
 * <ol>
 *   <li>claims the idempotency key (a repeat returns the earlier result),</li>
 *   <li>locks the accounts involved, customers first and bank accounts last, each group sorted by id,</li>
 *   <li>checks status, ownership, currency, daily limit and fraud rules,</li>
 *   <li>posts balanced ledger entries, and</li>
 *   <li>writes the audit entry and the outbox event.</li>
 * </ol>
 * Either all of that is saved, or none of it.
 */
@Service
public class TransactionService {

    private final AccountRepository accounts;
    private final AccountLocker locker;
    private final TransactionRepository transactions;
    private final LedgerPoster poster;
    private final IdempotencyService idempotency;
    private final RiskService risk;
    private final ExchangeRateService exchangeRates;
    private final OutboxWriter outbox;
    private final AuditService audit;
    private final Clock clock;

    public TransactionService(
            AccountRepository accounts,
            AccountLocker locker,
            TransactionRepository transactions,
            LedgerPoster poster,
            IdempotencyService idempotency,
            RiskService risk,
            ExchangeRateService exchangeRates,
            OutboxWriter outbox,
            AuditService audit,
            Clock clock) {
        this.accounts = accounts;
        this.locker = locker;
        this.transactions = transactions;
        this.poster = poster;
        this.idempotency = idempotency;
        this.risk = risk;
        this.exchangeRates = exchangeRates;
        this.outbox = outbox;
        this.audit = audit;
        this.clock = clock;
    }

    /** Simulated cash deposit: money comes from the bank's CASH account into the customer's account. */
    @Transactional
    public IdempotentResult deposit(AuthenticatedUser actor, Commands.Deposit command) {
        String fingerprint =
                IdempotencyService.fingerprint("DEPOSIT", command.accountId(), command.amount(), command.description());
        return idempotency.execute(actor.id(), command.idempotencyKey(), fingerprint, () -> {
            Account account = findAccessible(actor, command.accountId());
            Money amount = Money.parsePositive(command.amount(), Currency.getInstance(account.getCurrency()));
            Account cash = systemAccount(SystemRole.CASH, account.getCurrency());

            Map<UUID, Account> locked = lockCustomersThenSystem(List.of(account), List.of(cash));
            Account target = locked.get(account.getId());
            target.requireActive();

            LedgerTransaction transaction = LedgerTransaction.start(
                    TransactionType.DEPOSIT,
                    amount,
                    cash.getId(),
                    target.getId(),
                    command.description(),
                    actor.id(),
                    now());
            transactions.save(transaction);
            poster.post(
                    transaction,
                    List.of(
                            Posting.debit(locked.get(cash.getId()), amount.minorUnits()),
                            Posting.credit(target, amount.minorUnits())));
            transaction.complete(now());

            outbox.append(TransactionEvents.completed(transaction, cash, target));
            audit.record(AuditAction.DEPOSIT, "TRANSACTION", transaction.getId(), details(transaction, null, target));
            return transaction;
        });
    }

    /**
     * Gives a new customer their starting play money, as part of the sign-up transaction. It is an
     * ordinary balanced deposit from the bank's CASH account, so it shows up in statements and
     * reconciliation like any other money.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void welcomeCredit(User customer, UUID accountId, Money amount) {
        creditFromOutside(
                customer, accountId, amount, SystemRole.CASH, "Welcome money", Map.of("reason", "welcome money"));
    }

    /**
     * Adds money a customer paid by card, after Stripe confirmed the payment. Runs inside the
     * caller's transaction, which also marks the top-up as done, so the two can't drift apart.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public LedgerTransaction cardTopUp(User customer, UUID accountId, Money amount, UUID topUpId) {
        return creditFromOutside(
                customer,
                accountId,
                amount,
                SystemRole.CARD,
                "Card top-up",
                Map.of("reason", "card payment", "topUpId", topUpId));
    }

    // Money arriving from outside the bank: a balanced deposit from one of the bank's own accounts
    // (CASH, or CARD for card payments). It is recorded for the customer because there may be no
    // signed-in user (a sign-up, a payment provider's callback).
    private LedgerTransaction creditFromOutside(
            User customer,
            UUID accountId,
            Money amount,
            SystemRole from,
            String description,
            Map<String, ?> extraDetails) {
        Account account = accounts.findById(accountId)
                .filter(found -> found.isOwnedBy(customer.getId()))
                .orElseThrow(() -> ApiException.notFound("Account"));
        Account bank = systemAccount(from, account.getCurrency());
        Map<UUID, Account> locked = lockCustomersThenSystem(List.of(account), List.of(bank));
        Account target = locked.get(account.getId());

        LedgerTransaction transaction = LedgerTransaction.start(
                TransactionType.DEPOSIT, amount, bank.getId(), target.getId(), description, customer.getId(), now());
        transactions.save(transaction);
        poster.post(
                transaction,
                List.of(
                        Posting.debit(locked.get(bank.getId()), amount.minorUnits()),
                        Posting.credit(target, amount.minorUnits())));
        transaction.complete(now());

        outbox.append(TransactionEvents.completed(transaction, bank, target));
        Map<String, Object> details = details(transaction, null, target);
        details.put("transactionId", transaction.getId().toString());
        extraDetails.forEach((key, value) -> details.put(key, String.valueOf(value)));
        audit.recordFor(customer, AuditAction.DEPOSIT, details);
        return transaction;
    }

    /** Simulated cash withdrawal. Subject to the daily limit and fraud rules. */
    @Transactional
    public IdempotentResult withdraw(AuthenticatedUser actor, Commands.Withdrawal command) {
        String fingerprint = IdempotencyService.fingerprint(
                "WITHDRAWAL", command.accountId(), command.amount(), command.description());
        return idempotency.execute(actor.id(), command.idempotencyKey(), fingerprint, () -> {
            Account account = findAccessible(actor, command.accountId());
            Money amount = Money.parsePositive(command.amount(), Currency.getInstance(account.getCurrency()));
            Account cash = systemAccount(SystemRole.CASH, account.getCurrency());

            Map<UUID, Account> locked = lockCustomersThenSystem(List.of(account), List.of(cash));
            Account source = locked.get(account.getId());
            source.requireActive();
            return moveOrHold(
                    TransactionType.WITHDRAWAL,
                    AuditAction.WITHDRAWAL,
                    actor,
                    source,
                    locked.get(cash.getId()),
                    amount,
                    command.description());
        });
    }

    /** Sends money from one of the customer's accounts to any customer account in the same currency. */
    @Transactional
    public IdempotentResult transfer(AuthenticatedUser actor, Commands.Transfer command) {
        String fingerprint = IdempotencyService.fingerprint(
                "TRANSFER",
                command.sourceAccountId(),
                command.destinationAccountNumber(),
                command.amount(),
                command.description());
        return idempotency.execute(actor.id(), command.idempotencyKey(), fingerprint, () -> {
            Account source = findOwned(actor, command.sourceAccountId());
            Account destination = findCustomerAccountByNumber(command.destinationAccountNumber());
            if (source.getId().equals(destination.getId())) {
                throw new ApiException(ErrorCode.SAME_ACCOUNT, "Pick a different account to send money to");
            }
            Money amount = Money.parsePositive(command.amount(), Currency.getInstance(source.getCurrency()));

            Map<UUID, Account> locked = lockCustomersThenSystem(List.of(source, destination), List.of());
            Account lockedSource = locked.get(source.getId());
            Account lockedDestination = locked.get(destination.getId());
            lockedSource.requireActive();
            lockedDestination.requireActive();
            lockedDestination.requireCurrency(lockedSource.getCurrency());
            return moveOrHold(
                    TransactionType.TRANSFER,
                    AuditAction.TRANSFER,
                    actor,
                    lockedSource,
                    lockedDestination,
                    amount,
                    command.description());
        });
    }

    /**
     * Exchanges money between two of the customer's own accounts in different currencies.
     * The bank's FX accounts sit in the middle, so each currency still balances on its own:
     * EUR leaves the customer into FX-EUR, and USD leaves FX-USD into the customer.
     */
    @Transactional
    public IdempotentResult exchange(AuthenticatedUser actor, Commands.Exchange command) {
        String fingerprint = IdempotencyService.fingerprint(
                "EXCHANGE", command.sourceAccountId(), command.destinationAccountId(), command.amount());
        return idempotency.execute(actor.id(), command.idempotencyKey(), fingerprint, () -> {
            Account source = findOwned(actor, command.sourceAccountId());
            Account destination = findOwned(actor, command.destinationAccountId());
            Money amount = Money.parsePositive(command.amount(), Currency.getInstance(source.getCurrency()));
            ExchangeRateService.Quote quote =
                    exchangeRates.quote(amount, Currency.getInstance(destination.getCurrency()));
            Account fxSource = systemAccount(SystemRole.FX, source.getCurrency());
            Account fxTarget = systemAccount(SystemRole.FX, destination.getCurrency());

            Map<UUID, Account> locked =
                    lockCustomersThenSystem(List.of(source, destination), List.of(fxSource, fxTarget));
            Account lockedSource = locked.get(source.getId());
            Account lockedDestination = locked.get(destination.getId());
            lockedSource.requireActive();
            lockedDestination.requireActive();
            risk.checkDailyLimit(lockedSource, amount);

            LedgerTransaction transaction = LedgerTransaction.start(
                    TransactionType.EXCHANGE,
                    amount,
                    lockedSource.getId(),
                    lockedDestination.getId(),
                    "Exchange %s to %s".formatted(source.getCurrency(), destination.getCurrency()),
                    actor.id(),
                    now());
            transaction.recordExchange(quote.target(), quote.rate());
            transactions.save(transaction);
            poster.post(
                    transaction,
                    List.of(
                            Posting.debit(lockedSource, quote.source().minorUnits()),
                            Posting.credit(
                                    locked.get(fxSource.getId()), quote.source().minorUnits()),
                            Posting.debit(
                                    locked.get(fxTarget.getId()), quote.target().minorUnits()),
                            Posting.credit(lockedDestination, quote.target().minorUnits())));
            transaction.complete(now());

            outbox.append(TransactionEvents.completed(transaction, lockedSource, lockedDestination));
            Map<String, Object> details = details(transaction, lockedSource, lockedDestination);
            details.put("received", quote.target().toString());
            details.put("rate", quote.rate().toPlainString());
            audit.record(AuditAction.EXCHANGE, "TRANSACTION", transaction.getId(), details);
            return transaction;
        });
    }

    /**
     * Shared ending for withdrawals and transfers: check the limit, run the fraud rules, then either
     * move the money or park it in the SUSPENSE account until staff review it.
     */
    private LedgerTransaction moveOrHold(
            TransactionType type,
            AuditAction auditAction,
            AuthenticatedUser actor,
            Account source,
            Account destination,
            Money amount,
            String description) {
        risk.checkDailyLimit(source, amount);
        Optional<String> flag = risk.screen(source, amount, type);

        LedgerTransaction transaction = LedgerTransaction.start(
                type, amount, source.getId(), destination.getId(), description, actor.id(), now());
        transactions.save(transaction);

        if (flag.isPresent()) {
            // Suspense is a bank account, so it is locked after all customer accounts (see class comment).
            Account suspense = locker.lockAll(List.of(systemAccount(SystemRole.SUSPENSE, source.getCurrency())
                            .getId()))
                    .values()
                    .iterator()
                    .next();
            transaction.hold(flag.get());
            poster.post(
                    transaction,
                    List.of(Posting.debit(source, amount.minorUnits()), Posting.credit(suspense, amount.minorUnits())));
            outbox.append(TransactionEvents.held(transaction, source, now()));
            Map<String, Object> details = details(transaction, source, destination);
            details.put("reason", flag.get());
            audit.record(AuditAction.TRANSACTION_HELD, "TRANSACTION", transaction.getId(), details);
            return transaction;
        }

        poster.post(
                transaction,
                List.of(Posting.debit(source, amount.minorUnits()), Posting.credit(destination, amount.minorUnits())));
        transaction.complete(now());
        outbox.append(TransactionEvents.completed(transaction, source, destination));
        audit.record(auditAction, "TRANSACTION", transaction.getId(), details(transaction, source, destination));
        return transaction;
    }

    /**
     * Locks customer accounts first, then bank accounts. Because every code path uses this same
     * order, two transactions can never wait on each other in a circle.
     */
    private Map<UUID, Account> lockCustomersThenSystem(List<Account> customerAccounts, List<Account> systemAccounts) {
        Map<UUID, Account> locked = new LinkedHashMap<>(
                locker.lockAll(customerAccounts.stream().map(Account::getId).toList()));
        locked.putAll(locker.lockAll(systemAccounts.stream().map(Account::getId).toList()));
        return locked;
    }

    private Account findAccessible(AuthenticatedUser actor, UUID accountId) {
        Account account = accounts.findById(accountId)
                .filter(a -> a.getKind() == AccountKind.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound("Account"));
        if (!actor.isStaff() && !account.isOwnedBy(actor.id())) {
            // Same answer as "doesn't exist", so customers can't probe for other people's accounts.
            throw ApiException.notFound("Account");
        }
        return account;
    }

    private Account findOwned(AuthenticatedUser actor, UUID accountId) {
        return accounts.findById(accountId)
                .filter(account -> account.isOwnedBy(actor.id()))
                .orElseThrow(() -> ApiException.notFound("Account"));
    }

    private Account findCustomerAccountByNumber(String accountNumber) {
        return AccountNumbers.normalize(accountNumber)
                .flatMap(accounts::findByAccountNumber)
                .filter(account -> account.getKind() == AccountKind.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound("Destination account"));
    }

    private Account systemAccount(SystemRole role, String currency) {
        return accounts.findSystemAccount(role, currency)
                .orElseThrow(() -> new IllegalStateException("Missing %s account for %s".formatted(role, currency)));
    }

    private static Map<String, Object> details(LedgerTransaction transaction, Account source, Account destination) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("amount", transaction.amount().toString());
        details.put("type", transaction.getType().name());
        if (source != null) {
            details.put("sourceAccount", source.getAccountNumber());
        }
        if (destination != null) {
            details.put("destinationAccount", destination.getAccountNumber());
        }
        return details;
    }

    private Instant now() {
        return clock.instant();
    }
}
