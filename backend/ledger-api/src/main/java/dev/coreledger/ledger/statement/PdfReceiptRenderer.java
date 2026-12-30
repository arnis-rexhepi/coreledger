package dev.coreledger.ledger.statement;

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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

/** Draws a one-page PDF receipt for a single transaction, in the same style as the statements. */
@Component
public class PdfReceiptRenderer {

    private static final float MARGIN = 56f;
    private static final float PAGE_HEIGHT = PDRectangle.A5.getHeight();
    private static final float RIGHT = PDRectangle.A5.getWidth() - MARGIN;
    private static final float VALUE_X = MARGIN + 120f;

    private static final Color INK = new Color(0x15, 0x1B, 0x1A);
    private static final Color MUTED = new Color(0x6B, 0x72, 0x70);
    private static final Color RULE = new Color(0xE3, 0xE5, 0xE1);
    private static final Color BRAND = new Color(0x0F, 0x5F, 0x4C);
    private static final Color WARNING = new Color(0x9A, 0x5B, 0x0B);
    private static final Color DANGER = new Color(0xA2, 0x2B, 0x2B);

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm z", Locale.ENGLISH);

    private final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    /** Renders the receipt. Times are shown in the bank's time zone. */
    public byte[] render(TransactionDto transaction, ZoneId zone, Instant generatedAt) {
        try (PDDocument document = new PDDocument()) {
            document.getDocumentInformation().setTitle("Receipt " + transaction.id());
            document.getDocumentInformation().setAuthor("CoreLedger");
            PDPage page = new PDPage(PDRectangle.A5);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                draw(stream, transaction, zone, generatedAt);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void draw(PDPageContentStream s, TransactionDto t, ZoneId zone, Instant generatedAt) throws IOException {
        float y = PAGE_HEIGHT - MARGIN;
        rect(s, MARGIN, y - 14, 14, 14, BRAND);
        text(s, bold, 14, INK, MARGIN + 22, y - 12, "CoreLedger");
        textRight(s, regular, 9.5f, MUTED, RIGHT, y - 12, "Receipt");
        y -= 44;

        text(s, regular, 10, MUTED, MARGIN, y, title(t));
        y -= 28;
        text(s, bold, 24, INK, MARGIN, y, money(t.amount()));
        y -= 22;
        text(s, bold, 9.5f, statusColor(t.status()), MARGIN, y, statusText(t.status()));
        y -= 22;
        line(s, MARGIN, y, RIGHT, y);
        y -= 22;

        for (String[] row : rows(t, zone)) {
            text(s, regular, 9, MUTED, MARGIN, y, row[0]);
            for (String part : row[1].split("\n")) {
                text(s, regular, 9.5f, INK, VALUE_X, y, fit(part, RIGHT - VALUE_X));
                y -= 14;
            }
            y -= 6;
        }

        line(s, MARGIN, MARGIN + 34, RIGHT, MARGIN + 34);
        text(s, regular, 7.5f, MUTED, MARGIN, MARGIN + 20, "Generated " + STAMP.format(generatedAt.atZone(zone)) + ".");
        text(
                s,
                regular,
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
            case COMPLETED -> BRAND;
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
        return money.amount() + " " + money.currency();
    }

    private String fit(String value, float maxWidth) throws IOException {
        String safe = printable(value);
        if (width(safe) <= maxWidth) {
            return safe;
        }
        String shortened = safe;
        while (!shortened.isEmpty() && width(shortened + "...") > maxWidth) {
            shortened = shortened.substring(0, shortened.length() - 1);
        }
        return shortened + "...";
    }

    private float width(String value) throws IOException {
        return regular.getStringWidth(value) / 1000f * 9.5f;
    }

    // The built-in PDF fonts only know Western European characters; anything else becomes "?".
    private String printable(String value) {
        StringBuilder result = new StringBuilder(value.length());
        value.codePoints().forEach(codePoint -> {
            String character = new String(Character.toChars(codePoint));
            try {
                regular.encode(character);
                result.append(character);
            } catch (IOException | IllegalArgumentException e) {
                result.append('?');
            }
        });
        return result.toString();
    }

    private static void text(
            PDPageContentStream s, PDFont font, float size, Color color, float x, float y, String value)
            throws IOException {
        s.beginText();
        s.setFont(font, size);
        s.setNonStrokingColor(color);
        s.newLineAtOffset(x, y);
        s.showText(value);
        s.endText();
    }

    private static void textRight(
            PDPageContentStream s, PDFont font, float size, Color color, float right, float y, String value)
            throws IOException {
        text(s, font, size, color, right - font.getStringWidth(value) / 1000f * size, y, value);
    }

    private static void rect(PDPageContentStream s, float x, float y, float width, float height, Color color)
            throws IOException {
        s.setNonStrokingColor(color);
        s.addRect(x, y, width, height);
        s.fill();
    }

    private static void line(PDPageContentStream s, float x1, float y1, float x2, float y2) throws IOException {
        s.setStrokingColor(RULE);
        s.setLineWidth(0.75f);
        s.moveTo(x1, y1);
        s.lineTo(x2, y2);
        s.stroke();
    }
}
