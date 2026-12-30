package dev.coreledger.ledger.audit;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for the audit log. Read-only apart from inserts. */
public interface AuditRepository extends JpaRepository<AuditEntry, Long> {

    @Query("""
            select a from AuditEntry a
            where (:action is null or a.action = :action)
              and (:actorId is null or a.actorId = :actorId)
              and (:targetId is null or a.targetId = :targetId)
              and a.occurredAt >= :from and a.occurredAt < :to
            """)
    Page<AuditEntry> search(
            @Param("action") AuditAction action,
            @Param("actorId") UUID actorId,
            @Param("targetId") String targetId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);
}
