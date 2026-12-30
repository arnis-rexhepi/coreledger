package dev.coreledger.ledger.account;

import dev.coreledger.ledger.common.error.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Locks account rows (SELECT ... FOR UPDATE) before money moves.
 *
 * <p>Two rules prevent the classic concurrency bugs:
 * <ul>
 *   <li>Accounts are always locked in the same order (sorted by id). If transfer A→B and transfer B→A
 *       run at the same time, both try to lock the lower id first, so they queue up instead of
 *       each holding one lock and waiting forever for the other (a deadlock).</li>
 *   <li>After locking, the row is re-read from the database. Without that we might keep using a copy
 *       loaded earlier in the request, from before another transfer changed the balance (a lost update).</li>
 * </ul>
 */
@Component
public class AccountLocker {

    private final EntityManager entityManager;

    public AccountLocker(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Locks all given accounts in a fixed order and returns them by id. Must run inside a transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<UUID, Account> lockAll(Collection<UUID> accountIds) {
        Map<UUID, Account> locked = new LinkedHashMap<>();
        accountIds.stream().distinct().sorted().forEach(id -> locked.put(id, lock(id)));
        return locked;
    }

    private Account lock(UUID accountId) {
        Account account = entityManager.find(Account.class, accountId);
        if (account == null) {
            throw ApiException.notFound("Account");
        }
        // refresh() with a lock runs SELECT ... FOR UPDATE and overwrites any stale in-memory state.
        entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
        return account;
    }
}
