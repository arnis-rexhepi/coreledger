package dev.coreledger.ledger.idempotency;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Plain SQL access to the idempotency_keys table. */
@Repository
public class IdempotencyRepository {

    private final JdbcClient jdbcClient;

    public IdempotencyRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Tries to claim a key. Returns false if the key already exists.
     *
     * <p>If another request holding the same key is still running, Postgres makes this INSERT wait
     * until that request commits or rolls back, so we never see a half-finished first attempt.
     */
    public boolean claim(UUID userId, String key, String requestHash, Instant now) {
        int inserted = jdbcClient
                .sql("""
                        insert into idempotency_keys (user_id, idempotency_key, request_hash, created_at)
                        values (:userId, :key, :hash, :now)
                        on conflict do nothing
                        """)
                .param("userId", userId)
                .param("key", key)
                .param("hash", requestHash)
                .param("now", java.sql.Timestamp.from(now))
                .update();
        return inserted == 1;
    }

    public Optional<StoredKey> find(UUID userId, String key) {
        return jdbcClient
                .sql("""
                        select request_hash, transaction_id from idempotency_keys
                        where user_id = :userId and idempotency_key = :key
                        """)
                .param("userId", userId)
                .param("key", key)
                .query((rs, _) ->
                        new StoredKey(rs.getString("request_hash"), rs.getObject("transaction_id", UUID.class)))
                .optional();
    }

    public void attachTransaction(UUID userId, String key, UUID transactionId) {
        jdbcClient
                .sql("""
                        update idempotency_keys set transaction_id = :transactionId
                        where user_id = :userId and idempotency_key = :key
                        """)
                .param("transactionId", transactionId)
                .param("userId", userId)
                .param("key", key)
                .update();
    }

    public int deleteOlderThan(Instant cutoff) {
        return jdbcClient
                .sql("delete from idempotency_keys where created_at < :cutoff")
                .param("cutoff", java.sql.Timestamp.from(cutoff))
                .update();
    }

    /** What we stored for a key the first time it was used. */
    public record StoredKey(String requestHash, UUID transactionId) {}
}
