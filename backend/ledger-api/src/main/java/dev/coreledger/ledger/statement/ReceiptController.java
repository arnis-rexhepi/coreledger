package dev.coreledger.ledger.statement;

import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.CurrentUser;
import dev.coreledger.ledger.transaction.TransactionAccess;
import dev.coreledger.ledger.transaction.TransactionDtos.TransactionDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** PDF receipts for single transactions. */
@Tag(name = "Statements")
@RestController
public class ReceiptController {

    private final TransactionAccess access;
    private final PdfReceiptRenderer renderer;
    private final CurrentUser currentUser;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public ReceiptController(
            TransactionAccess access,
            PdfReceiptRenderer renderer,
            CurrentUser currentUser,
            CoreLedgerProperties properties,
            Clock clock) {
        this.access = access;
        this.renderer = renderer;
        this.currentUser = currentUser;
        this.properties = properties;
        this.clock = clock;
    }

    /** A one-page PDF receipt, with the same access rules as viewing the transaction. */
    @Operation(summary = "Download a transaction receipt as PDF")
    @GetMapping(value = "/api/v1/transactions/{id}/receipt", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        TransactionDto transaction = access.visibleTo(id, currentUser.require());
        byte[] pdf = renderer.render(transaction, properties.bankZone(), clock.instant());
        String name = "coreledger-receipt-" + transaction.id().toString().substring(0, 8) + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name).build().toString())
                .body(pdf);
    }
}
