package dev.coreledger.ledger.outbox;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for outbox events. */
public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Takes the oldest unpublished events and locks them. SKIP LOCKED means a second copy of the
     * API (for example during a rolling deploy) picks different rows instead of sending the same event twice.
     */
    @Query(value = """
                    select * from outbox_events
                    where published_at is null
                    order by created_at, id
                    limit :limit
                    for update skip locked
                    """, nativeQuery = true)
    List<OutboxEvent> lockNextBatch(@Param("limit") int limit);

    long countByPublishedAtIsNull();

    Page<OutboxEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
