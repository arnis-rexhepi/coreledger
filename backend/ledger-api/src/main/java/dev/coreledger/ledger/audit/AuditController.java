package dev.coreledger.ledger.audit;

import dev.coreledger.ledger.admin.StaffPrivacy;
import dev.coreledger.ledger.common.web.PageResponse;
import dev.coreledger.ledger.common.web.Paging;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Staff view of the audit log. */
@Tag(name = "Admin: audit log")
@RestController
@RequestMapping("/api/v1/admin/audit-log")
public class AuditController {

    private final AuditRepository repository;
    private final StaffPrivacy privacy;

    private final Clock clock;

    public AuditController(AuditRepository repository, StaffPrivacy privacy, Clock clock) {
        this.repository = repository;
        this.privacy = privacy;
        this.clock = clock;
    }

    /** Searches the audit log, newest first. */
    @Operation(summary = "Search the audit log")
    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<AuditEntryDto> search(
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        Instant rangeTo = to != null ? to : clock.instant().plus(1, ChronoUnit.MINUTES);
        Instant rangeFrom = from != null ? from : Instant.EPOCH;
        StaffPrivacy.View view = privacy.view();
        return PageResponse.of(
                repository.search(
                        action,
                        actorId,
                        targetId == null || targetId.isBlank() ? null : targetId.trim(),
                        rangeFrom,
                        rangeTo,
                        Paging.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt", "id"))),
                entry -> view.auditEntry(AuditEntryDto.of(entry)));
    }
}
