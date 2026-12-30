package dev.coreledger.ledger.transaction;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for ledger entries. */
public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByTransactionIdOrderById(UUID transactionId);

    /** An account's entries joined with their transaction, newest first, for the activity list. */
    @Query(value = """
                    select new dev.coreledger.ledger.transaction.ActivityRow(
                        e.id, e.transactionId, t.type, t.status, e.amountMinor, e.balanceAfterMinor, e.currency,
                        t.description, t.sourceAccountId, t.destinationAccountId, t.flagReason, e.createdAt)
                    from LedgerEntry e, LedgerTransaction t
                    where t.id = e.transactionId and e.accountId = :accountId
                    order by e.id desc
                    """, countQuery = "select count(e) from LedgerEntry e where e.accountId = :accountId")
    Page<ActivityRow> findActivity(@Param("accountId") UUID accountId, Pageable pageable);

    /**
     * Like {@link #findActivity}, filtered. {@code pattern} is a lower-case LIKE pattern matched
     * against the description, the other side's name and account number; {@code direction} is
     * ALL, IN (money received) or OUT (money sent).
     */
    @Query(value = """
                    select new dev.coreledger.ledger.transaction.ActivityRow(
                        e.id, e.transactionId, t.type, t.status, e.amountMinor, e.balanceAfterMinor, e.currency,
                        t.description, t.sourceAccountId, t.destinationAccountId, t.flagReason, e.createdAt)
                    """ + ACTIVITY_SEARCH + " order by e.id desc", countQuery = "select count(e) " + ACTIVITY_SEARCH)
    Page<ActivityRow> searchActivity(
            @Param("accountId") UUID accountId,
            @Param("pattern") String pattern,
            @Param("direction") String direction,
            @Param("types") List<TransactionType> types,
            Pageable pageable);

    // The other side is the destination for money going out and the source for money coming in.
    String ACTIVITY_SEARCH = """
            from LedgerEntry e
            join LedgerTransaction t on t.id = e.transactionId
            left join Account other on other.id =
                (case when e.amountMinor < 0 then t.destinationAccountId else t.sourceAccountId end)
            left join User holder on holder.id = other.customerId
            where e.accountId = :accountId
              and t.type in :types
              and (:direction = 'ALL'
                   or (:direction = 'IN' and e.amountMinor > 0)
                   or (:direction = 'OUT' and e.amountMinor < 0))
              and (:pattern = '%%'
                   or lower(coalesce(t.description, '')) like :pattern escape '!'
                   or lower(coalesce(holder.fullName, '')) like :pattern escape '!'
                   or lower(coalesce(other.accountNumber, '')) like :pattern escape '!')
            """;

    /** Entries in a time range, oldest first, for statements. */
    @Query("""
            select new dev.coreledger.ledger.transaction.ActivityRow(
                e.id, e.transactionId, t.type, t.status, e.amountMinor, e.balanceAfterMinor, e.currency,
                t.description, t.sourceAccountId, t.destinationAccountId, t.flagReason, e.createdAt)
            from LedgerEntry e, LedgerTransaction t
            where t.id = e.transactionId and e.accountId = :accountId
              and e.createdAt >= :from and e.createdAt < :to
            order by e.id
            """)
    List<ActivityRow> findActivityBetween(
            @Param("accountId") UUID accountId, @Param("from") Instant from, @Param("to") Instant to);

    /** The last entry before a moment: its balance is the opening balance of a statement. */
    Optional<LedgerEntry> findFirstByAccountIdAndCreatedAtLessThanOrderByIdDesc(UUID accountId, Instant before);

    /** Daily balance history for the account chart: the last balance of each day in the range. */
    @Query(value = """
                    select distinct on (day) day, balance_after_minor
                    from (
                        select cast(created_at at time zone :zone as date) as day, balance_after_minor, id
                        from ledger_entries
                        where account_id = :accountId and created_at >= :from
                    ) entries
                    order by day, id desc
                    """, nativeQuery = true)
    List<Object[]> dailyClosingBalances(
            @Param("accountId") UUID accountId, @Param("from") Instant from, @Param("zone") String zone);
}
