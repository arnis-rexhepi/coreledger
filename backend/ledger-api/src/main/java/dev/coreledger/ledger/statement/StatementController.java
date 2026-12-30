package dev.coreledger.ledger.statement;

import dev.coreledger.ledger.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Downloads account statements. */
@Tag(name = "Statements")
@RestController
public class StatementController {

    private final StatementService statementService;
    private final CurrentUser currentUser;

    public StatementController(StatementService statementService, CurrentUser currentUser) {
        this.statementService = statementService;
        this.currentUser = currentUser;
    }

    /** Returns a PDF or CSV statement for whole days from {@code from} to {@code to}, both included. */
    @Operation(summary = "Download a statement")
    @GetMapping("/api/v1/accounts/{accountId}/statement")
    public ResponseEntity<byte[]> download(
            @PathVariable UUID accountId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "PDF") StatementFormat format) {
        StatementService.RenderedStatement statement =
                statementService.generate(currentUser.require(), accountId, from, to, format);
        MediaType type = statement.format() == StatementFormat.PDF
                ? MediaType.APPLICATION_PDF
                : new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(type)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(statement.fileName())
                                .build()
                                .toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(statement.content());
    }
}
