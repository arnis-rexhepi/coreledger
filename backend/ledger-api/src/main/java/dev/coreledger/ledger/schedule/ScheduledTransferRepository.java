package dev.coreledger.ledger.schedule;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for scheduled transfers. */
public interface ScheduledTransferRepository extends JpaRepository<ScheduledTransfer, UUID> {

    List<ScheduledTransfer> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    @Query("""
            select count(s) > 0 from ScheduledTransfer s
            where s.status = dev.coreledger.ledger.schedule.ScheduleStatus.ACTIVE
              and (s.sourceAccountId = :accountId or s.destinationAccountId = :accountId)
            """)
    boolean existsActiveForAccount(@Param("accountId") UUID accountId);

    /**
     * Finds the next due schedule. Schedules that another worker is running right now are locked,
     * and SKIP LOCKED steps over them instead of waiting.
     */
    @Query(value = """
                    select id from scheduled_transfers
                    where status = 'ACTIVE' and next_run_date <= :today
                    order by next_run_date, id
                    limit 1
                    for update skip locked
                    """, nativeQuery = true)
    Optional<UUID> findNextDueId(@Param("today") LocalDate today);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ScheduledTransfer s where s.id = :id")
    Optional<ScheduledTransfer> findForUpdate(@Param("id") UUID id);

    long countByStatus(ScheduleStatus status);
}
