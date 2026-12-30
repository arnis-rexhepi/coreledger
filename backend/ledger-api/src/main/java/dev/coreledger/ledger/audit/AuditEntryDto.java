package dev.coreledger.ledger.audit;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One audit log row as returned by the API. {@code details} is raw JSON. */
public record AuditEntryDto(
        Long id,
        Instant occurredAt,
        @Nullable UUID actorId,
        @Nullable String actorEmail,
        @Nullable String actorRole,
        AuditAction action,
        @Nullable String targetType,
        @Nullable String targetId,
        @Nullable String details,
        @Nullable String ipAddress) {

    static AuditEntryDto of(AuditEntry entry) {
        return new AuditEntryDto(
                entry.getId(),
                entry.getOccurredAt(),
                entry.getActorId(),
                entry.getActorEmail(),
                entry.getActorRole(),
                entry.getAction(),
                entry.getTargetType(),
                entry.getTargetId(),
                entry.getDetails(),
                entry.getIpAddress());
    }
}
