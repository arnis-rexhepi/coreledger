package dev.coreledger.ledger.audit;

import dev.coreledger.ledger.common.web.ClientInfo;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.security.CurrentUser;
import dev.coreledger.ledger.user.User;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the audit log. {@link #record} joins the caller's database transaction, so the
 * audit row is saved together with the change, or not at all if the change rolls back.
 */
@Service
public class AuditService {

    private final AuditRepository repository;
    private final CurrentUser currentUser;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public AuditService(AuditRepository repository, CurrentUser currentUser, JsonMapper jsonMapper, Clock clock) {
        this.repository = repository;
        this.currentUser = currentUser;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /** Records an action by the signed-in user, or by the system if nobody is signed in (background jobs). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, String targetType, Object targetId, Map<String, ?> details) {
        Optional<AuthenticatedUser> actor = currentUser.find();
        save(new AuditEntry(
                clock.instant(),
                actor.map(AuthenticatedUser::id).orElse(null),
                actor.map(AuthenticatedUser::email).orElse(null),
                actor.map(user -> user.role().name()).orElse("SYSTEM"),
                action,
                targetType,
                targetId == null ? null : targetId.toString(),
                jsonMapper.writeValueAsString(details),
                clientIp()));
    }

    /** Records an action by a user who is not signed in yet (registration, sign-in). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFor(User user, AuditAction action, Map<String, ?> details) {
        save(new AuditEntry(
                clock.instant(),
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                action,
                "USER",
                user.getId().toString(),
                jsonMapper.writeValueAsString(details),
                clientIp()));
    }

    /**
     * Records a failed sign-in in its own transaction. The surrounding request fails with an error
     * and rolls back, but the failed attempt must still be logged.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAnonymous(AuditAction action, UUID actorId, String email, Map<String, ?> details) {
        save(new AuditEntry(
                clock.instant(),
                actorId,
                email,
                "ANONYMOUS",
                action,
                "USER",
                actorId == null ? null : actorId.toString(),
                jsonMapper.writeValueAsString(details),
                clientIp()));
    }

    private void save(AuditEntry entry) {
        repository.save(entry);
    }

    private static String clientIp() {
        return ClientInfo.ip();
    }
}
