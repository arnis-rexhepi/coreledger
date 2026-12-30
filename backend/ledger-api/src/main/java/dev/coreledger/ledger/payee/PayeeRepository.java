package dev.coreledger.ledger.payee;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayeeRepository extends JpaRepository<Payee, UUID> {

    List<Payee> findByCustomerIdOrderByNicknameAsc(UUID customerId);

    Optional<Payee> findByIdAndCustomerId(UUID id, UUID customerId);

    boolean existsByCustomerIdAndAccountId(UUID customerId, UUID accountId);

    long countByCustomerId(UUID customerId);
}
