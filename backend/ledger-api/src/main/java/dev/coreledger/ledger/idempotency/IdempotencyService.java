package dev.coreledger.ledger.idempotency;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.transaction.TransactionRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes money operations safe to retry. The client sends an Idempotency-Key header; the first
 * request with a key does the work, and any repeat gets the same transaction back.
 *
 * <p>The key is claimed in the same database transaction as the money movement. If the operation
 * fails, the claim rolls back with it and the client may retry with the same key.
 */
@Service
public class IdempotencyService {

    private static final Pattern KEY_FORMAT = Pattern.compile("[A-Za-z0-9_.:\\-]{8,128}");

    private final IdempotencyRepository repository;
    private final TransactionRepository transactions;
    private final EntityManager entityManager;
    private final Clock clock;

    public IdempotencyService(
            IdempotencyRepository repository,
            TransactionRepository transactions,
            EntityManager entityManager,
            Clock clock) {
        this.repository = repository;
        this.transactions = transactions;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /**
     * Runs the operation once per (user, key). A repeat with the same request returns the stored
     * transaction; a repeat with a different request is rejected, because that is almost always a client bug.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public IdempotentResult execute(
            UUID userId, String key, String requestHash, Supplier<LedgerTransaction> operation) {
        if (key == null || !KEY_FORMAT.matcher(key).matches()) {
            throw new ApiException(
                    ErrorCode.IDEMPOTENCY_KEY_MISSING,
                    "Send an Idempotency-Key header of 8-128 letters, digits or - _ . :");
        }
        if (!repository.claim(userId, key, requestHash, clock.instant())) {
            return replay(userId, key, requestHash);
        }
        LedgerTransaction transaction = operation.get();
        // The transaction row must exist before the key can point at it (foreign key).
        entityManager.flush();
        repository.attachTransaction(userId, key, transaction.getId());
        return new IdempotentResult(transaction, false);
    }

    private IdempotentResult replay(UUID userId, String key, String requestHash) {
        IdempotencyRepository.StoredKey stored = repository
                .find(userId, key)
                .orElseThrow(() -> new IllegalStateException("Idempotency key vanished: " + key));
        if (!stored.requestHash().equals(requestHash)) {
            throw new ApiException(
                    ErrorCode.IDEMPOTENCY_KEY_REUSED, "This Idempotency-Key was already used for a different request");
        }
        LedgerTransaction original = transactions
                .findById(Objects.requireNonNull(stored.transactionId()))
                .orElseThrow(() -> new IllegalStateException("Transaction missing for key " + key));
        return new IdempotentResult(original, true);
    }

    /** A stable fingerprint of the request fields, used to spot a key reused for a different request. */
    public static String fingerprint(Object... parts) {
        String joined = Stream.of(parts).map(String::valueOf).collect(Collectors.joining("|"));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(joined.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The transaction for a request, and whether it was replayed from an earlier request. */
    public record IdempotentResult(LedgerTransaction transaction, boolean replayed) {}
}
