package dev.coreledger.ledger.request;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, UUID> {

    Optional<PaymentRequest> findByCode(String code);

    /** Locks the request row, so two people paying the same link at once can't both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PaymentRequest r where r.code = :code")
    Optional<PaymentRequest> lockByCode(@Param("code") String code);

    List<PaymentRequest> findByRequesterIdOrderByCreatedAtDesc(UUID requesterId, Limit limit);

    long countByRequesterIdAndStatus(UUID requesterId, PaymentRequestStatus status);
}
