package dev.coreledger.ledger.auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Database access for refresh tokens. */
interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /** Locked so two refreshes with the same token can't both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.tokenHash = :hash")
    Optional<RefreshToken> findByHashForUpdate(@Param("hash") String hash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update RefreshToken t set t.revokedAt = :now where t.familyId = :familyId and t.revokedAt is null")
    int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

    /** Signs the user out everywhere, optionally keeping one session (the one making the request). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update RefreshToken t set t.revokedAt = :now
            where t.userId = :userId and t.revokedAt is null
              and (:keepFamily is null or t.familyId <> :keepFamily)
            """)
    int revokeAllForUser(@Param("userId") UUID userId, @Param("keepFamily") UUID keepFamily, @Param("now") Instant now);

    /**
     * The newest token of every session that can still be used, newest session first. Rotated
     * tokens are left out because a session's newest token is never rotated.
     */
    @Query("""
            select t from RefreshToken t
            where t.userId = :userId and t.revokedAt is null and t.rotatedAt is null and t.expiresAt > :now
            order by t.createdAt desc
            """)
    List<RefreshToken> findActiveSessions(@Param("userId") UUID userId, @Param("now") Instant now);

    @Query("select count(t) > 0 from RefreshToken t where t.familyId = :familyId and t.userId = :userId")
    boolean existsFamilyForUser(@Param("familyId") UUID familyId, @Param("userId") UUID userId);
}
