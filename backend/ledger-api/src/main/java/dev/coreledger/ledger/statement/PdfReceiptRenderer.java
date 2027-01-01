package dev.coreledger.ledger.statement;

import static dev.coreledger.ledger.statement.PdfPen.BRAND;
import static dev.coreledger.ledger.statement.PdfPen.CREDIT;
import static dev.coreledger.ledger.statement.PdfPen.DANGER;
import static dev.coreledger.ledger.statement.PdfPen.INK;
import static dev.coreledger.ledger.statement.PdfPen.MUTED;
import static dev.coreledger.ledger.statement.PdfPen.RULE;
import static dev.coreledger.ledger.statement.PdfPen.STAMP;
import static dev.coreledger.ledger.statement.PdfPen.WARNING;

import dev.coreledger.ledger.account.AccountNumbers;
import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.transaction.TransactionDtos.PartyDto;
import dev.coreledger.ledger.transaction.TransactionDtos.TransactionDto;
import dev.coreledger.ledger.transaction.TransactionStatus;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.springframework.stereotype.Component;

/** Draws a one-page PDF receipt for a single transaction, in the same style as the statements. */
@Component
public class PdfReceiptRenderer {

    private static final float MARGIN = 56f;
    private static final float PAGE_HEIGHT = PDRectangle.A5.getHeight();
    private static final float RIGHT = PDRectangle.A5.getWidth() - MARGIN;
    private static final float VALUE_X = MARGIN + 120f;

    /** Renders the receipt. Times are shown in the bank's time zone. */
    public byte[] render(TransactionDto transaction, ZoneId zone, Instant generatedAt) {
        try (PDDocument document = new PDDocument()) {
            document.getDocumentInformation().setTitle("Receipt " + transaction.id());
            document.getDocumentInformation().setAuthor("CoreLedger");
            PDPage page = new PDPage(PDRectangle.A5);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                draw(new PdfPen(stream), transaction, zone, generatedAt);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void draw(PdfPen pen, TransactionDto t, ZoneId zone, Instant generatedAt) throws IOException {
        float y = PAGE_HEIGHT - MARGIN;
        pen.rect(MARGIN, y - 14, 14, 14, BRAND);
        pen.text(pen.bold, 14, INK, MARGIN + 22, y - 12, "CoreLedger");
        pen.textRight(pen.regular, 9.5f, MUTED, RIGHT, y - 12, "Receipt");
        y -= 44;

        pen.text(pen.regular, 10, MUTED, MARGIN, y, title(t));
        y -= 28;
        pen.text(pen.bold, 24, INK, MARGIN, y, money(t.amount()));
        y -= 22;
        pen.text(pen.bold, 9.5f, statusColor(t.status()), MARGIN, y, statusText(t.status()));
        y -= 22;
        pen.line(MARGIN, y, RIGHT, y, RULE);
        y -= 22;

        for (String[] row : rows(t, zone)) {
            pen.text(pen.regular, 9, MUTED, MARGIN, y, row[0]);
            for (String part : row[1].split("\n")) {
                pen.text(pen.regular, 9.5f, INK, VALUE_X, y, PdfPen.fit(pen.regular, 9.5f, part, RIGHT - VALUE_X));
                y -= 14;
            }
            y -= 6;
        }

        pen.line(MARGIN, MARGIN + 34, RIGHT, MARGIN + 34, RULE);
        pen.text(
                pen.regular,
                7.5f,
                MUTED,
                MARGIN,
                MARGIN + 20,
                "Generated " + STAMP.format(generatedAt.atZone(zone)) + ".");
        pen.text(
                pen.regular,
                7.5f,
                MUTED,
                MARGIN,
                MARGIN + 9,
                "CoreLedger is a demonstration bank. All money is simulated.");
    }

    private static List<String[]> rows(TransactionDto t, ZoneId zone) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] {"Reference", t.id().toString()});
        Instant when = t.completedAt() != null ? t.completedAt() : t.createdAt();
        rows.add(new String[] {"Date", STAMP.format(when.atZone(zone))});
        rows.add(new String[] {"From", party(t.source())});
        rows.add(new String[] {"To", party(t.destination())});
        if (t.counterAmount() != null) {
            rows.add(new String[] {"Received", money(t.counterAmount())});
            rows.add(new String[] {
                "Rate",
                "1 " + t.amount().currency() + " = " + t.exchangeRate() + " "
                        + t.counterAmount().currency()
            });
        }
        if (t.description() != null && !t.description().isBlank()) {
            rows.add(new String[] {"Description", t.description()});
        }
        if (t.reviewNote() != null && !t.reviewNote().isBlank()) {
            rows.add(new String[] {"Review note", t.reviewNote()});
        }
        return rows;
    }

    private static String title(TransactionDto t) {
        return switch (t.type()) {
            case DEPOSIT -> "Deposit";
            case WITHDRAWAL -> "Withdrawal";
            case TRANSFER -> "Transfer";
            case EXCHANGE -> "Currency exchange";
        };
    }

    private static String statusText(TransactionStatus status) {
        return switch (status) {
            case COMPLETED -> "Completed";
            case PENDING_REVIEW -> "Held for review";
            case REJECTED -> "Returned to sender";
        };
    }

    private static Color statusColor(TransactionStatus status) {
        return switch (status) {
            case COMPLETED -> CREDIT;
            case PENDING_REVIEW -> WARNING;
            case REJECTED -> DANGER;
        };
    }

    private static String party(PartyDto party) {
        if (party.accountNumber() == null) {
            return party.label() == null ? "CoreLedger" : party.label();
        }
        String name = party.holderName() == null ? "" : party.holderName();
        if (party.label() != null) {
            name = name.isEmpty() ? party.label() : name + " - " + party.label();
        }
        return name + "\n" + AccountNumbers.format(party.accountNumber());
    }

    private static String money(MoneyDto money) {
        return PdfPen.money(money.amount(), money.currency());
    }
}
