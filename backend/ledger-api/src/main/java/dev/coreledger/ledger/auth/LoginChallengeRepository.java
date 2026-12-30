package dev.coreledger.ledger.auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for pending two-factor sign-ins. */
interface LoginChallengeRepository extends JpaRepository<LoginChallenge, UUID> {

    /** Locked so two guesses sent at once are both counted. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from LoginChallenge c where c.tokenHash = :hash")
    Optional<LoginChallenge> findByHashForUpdate(@Param("hash") String hash);

    @Modifying
    @Query("delete from LoginChallenge c where c.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);
}
