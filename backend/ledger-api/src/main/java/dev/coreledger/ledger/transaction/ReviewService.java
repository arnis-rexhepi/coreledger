package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountKind;
import dev.coreledger.ledger.account.AccountLocker;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.account.SystemRole;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.outbox.OutboxWriter;
import dev.coreledger.ledger.security.AuthenticatedUser;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Staff decisions on transactions held by the fraud rules. While held, the money sits in the
 * SUSPENSE account: approving moves it on to the destination, rejecting returns it to the sender.
 */
@Service
public class ReviewService {

    private final TransactionRepository transactions;
    private final AccountRepository accounts;
    private final AccountLocker locker;
    private final LedgerPoster poster;
    private final OutboxWriter outbox;
    private final AuditService audit;
    private final Clock clock;

    public ReviewService(
            TransactionRepository transactions,
            AccountRepository accounts,
            AccountLocker locker,
            LedgerPoster poster,
            OutboxWriter outbox,
            AuditService audit,
            Clock clock) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.locker = locker;
        this.poster = poster;
        this.outbox = outbox;
        this.audit = audit;
        this.clock = clock;
    }

    /** Releases the held money to the destination. Fails if the destination can no longer receive money. */
    @Transactional
    public LedgerTransaction approve(UUID transactionId, String note, AuthenticatedUser reviewer) {
        LedgerTransaction transaction = lockPending(transactionId);
        Account destination = lockOne(transaction.getDestinationAccountId());
        if (destination.getKind() == AccountKind.CUSTOMER) {
            destination.requireActive();
        }
        Account suspense = lockSuspense(transaction.getCurrency());
        Account source = accounts.findById(transaction.getSourceAccountId()).orElseThrow();

        Instant now = clock.instant();
        transaction.approve(reviewer.id(), note, now);
        poster.post(
                transaction,
                List.of(
                        Posting.debit(suspense, transaction.getAmountMinor()),
                        Posting.credit(destination, transaction.getAmountMinor())));

        outbox.append(TransactionEvents.reviewed(transaction, source));
        outbox.append(TransactionEvents.completed(transaction, source, destination));
        audit.record(AuditAction.TRANSACTION_APPROVED, "TRANSACTION", transaction.getId(), details(transaction, note));
        return transaction;
    }

    /**
     * Returns the held money to the sender. This always works, even if the sender's account was
     * frozen in the meantime, because the money belongs to them.
     */
    @Transactional
    public LedgerTransaction reject(UUID transactionId, String note, AuthenticatedUser reviewer) {
        LedgerTransaction transaction = lockPending(transactionId);
        Account source = lockOne(transaction.getSourceAccountId());
        Account suspense = lockSuspense(transaction.getCurrency());

        transaction.reject(reviewer.id(), note, clock.instant());
        poster.post(
                transaction,
                List.of(
                        Posting.debit(suspense, transaction.getAmountMinor()),
                        Posting.credit(source, transaction.getAmountMinor())));

        outbox.append(TransactionEvents.reviewed(transaction, source));
        audit.record(AuditAction.TRANSACTION_REJECTED, "TRANSACTION", transaction.getId(), details(transaction, note));
        return transaction;
    }

    private LedgerTransaction lockPending(UUID transactionId) {
        LedgerTransaction transaction =
                transactions.findForUpdate(transactionId).orElseThrow(() -> ApiException.notFound("Transaction"));
        transaction.requirePending();
        return transaction;
    }

    // Customer account first, then the bank's suspense account, the same order the transfer code uses.
    private Account lockOne(UUID accountId) {
        return locker.lockAll(List.of(accountId)).get(accountId);
    }

    private Account lockSuspense(String currency) {
        Account suspense =
                accounts.findSystemAccount(SystemRole.SUSPENSE, currency).orElseThrow();
        return lockOne(suspense.getId());
    }

    private static Map<String, Object> details(LedgerTransaction transaction, String note) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("amount", transaction.amount().toString());
        details.put("flagReason", transaction.getFlagReason());
        details.put("note", note == null ? "" : note);
        return details;
    }
}
