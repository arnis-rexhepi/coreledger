package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.admin.StaffPrivacy;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.transaction.TransactionDtos.TransactionDto;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who may see a transaction: staff, and customers who own one of its two accounts. Anyone else
 * gets "not found", so they can't even learn that the id exists. The shared demo staff account
 * sees real customers' details masked, as on every other staff screen.
 */
@Component
public class TransactionAccess {

    private final TransactionRepository transactions;
    private final AccountRepository accounts;
    private final TransactionViews views;
    private final StaffPrivacy privacy;

    public TransactionAccess(
            TransactionRepository transactions,
            AccountRepository accounts,
            TransactionViews views,
            StaffPrivacy privacy) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.views = views;
        this.privacy = privacy;
    }

    /** The transaction as the user may see it, or a 404 error. */
    @Transactional(readOnly = true)
    public TransactionDto visibleTo(UUID id, AuthenticatedUser user) {
        LedgerTransaction transaction =
                transactions.findById(id).orElseThrow(() -> ApiException.notFound("Transaction"));
        if (involves(transaction, user)) {
            return views.transaction(transaction);
        }
        if (!user.isStaff()) {
            throw ApiException.notFound("Transaction");
        }
        return views.transactions(List.of(transaction), privacy.view()::showsInFull)
                .getFirst();
    }

    private boolean involves(LedgerTransaction transaction, AuthenticatedUser user) {
        return accounts
                .findAllById(List.of(transaction.getSourceAccountId(), transaction.getDestinationAccountId()))
                .stream()
                .anyMatch(account -> account.isOwnedBy(user.id()));
    }
}
