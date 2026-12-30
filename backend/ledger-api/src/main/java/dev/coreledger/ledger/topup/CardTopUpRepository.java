package dev.coreledger.ledger.topup;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardTopUpRepository extends JpaRepository<CardTopUp, UUID> {

    Optional<CardTopUp> findByStripeSessionId(String stripeSessionId);

    /**
     * Locks the top-up row. The customer's return from Stripe and Stripe's own callback can arrive
     * at the same moment; the lock makes the second one wait and then see the money already added.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from CardTopUp t where t.id = :id")
    Optional<CardTopUp> lockById(@Param("id") UUID id);
}
