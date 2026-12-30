package dev.coreledger.ledger.transaction;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for transactions. */
public interface TransactionRepository extends JpaRepository<LedgerTransaction, UUID> {

    /** Locks a transaction row so two staff members can't review the same one at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from LedgerTransaction t where t.id = :id")
    Optional<LedgerTransaction> findForUpdate(@Param("id") UUID id);

    /**
     * Money that left an account since a moment, counting held (not yet approved) transactions too.
     * Called while the account is locked, so no other transfer can slip in between check and posting.
     */
    @Query("""
            select coalesce(sum(t.amountMinor), 0) from LedgerTransaction t
            where t.sourceAccountId = :accountId
              and t.createdAt >= :since
              and t.status <> dev.coreledger.ledger.transaction.TransactionStatus.REJECTED
              and t.type in (dev.coreledger.ledger.transaction.TransactionType.TRANSFER,
                             dev.coreledger.ledger.transaction.TransactionType.WITHDRAWAL,
                             dev.coreledger.ledger.transaction.TransactionType.EXCHANGE)
            """)
    long sumOutgoingSince(@Param("accountId") UUID accountId, @Param("since") Instant since);

    @Query("""
            select count(t) from LedgerTransaction t
            where t.sourceAccountId = :accountId
              and t.createdAt >= :since
              and t.type in (dev.coreledger.ledger.transaction.TransactionType.TRANSFER,
                             dev.coreledger.ledger.transaction.TransactionType.WITHDRAWAL)
            """)
    long countOutgoingSince(@Param("accountId") UUID accountId, @Param("since") Instant since);

    Page<LedgerTransaction> findByStatus(TransactionStatus status, Pageable pageable);

    long countByStatus(TransactionStatus status);

    boolean existsBySourceAccountIdAndStatus(UUID sourceAccountId, TransactionStatus status);

    @Query("""
            select t from LedgerTransaction t
            where t.sourceAccountId in :accountIds or t.destinationAccountId in :accountIds
            """)
    Page<LedgerTransaction> findInvolving(@Param("accountIds") Collection<UUID> accountIds, Pageable pageable);

    @Query("select t from LedgerTransaction t where (:status is null or t.status = :status)")
    Page<LedgerTransaction> search(@Param("status") TransactionStatus status, Pageable pageable);
}
