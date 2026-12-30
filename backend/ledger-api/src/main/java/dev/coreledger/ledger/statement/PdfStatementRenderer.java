package dev.coreledger.ledger.statement;

import dev.coreledger.ledger.account.AccountNumbers;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

/** Draws a statement as an A4 PDF: header, summary, and a table that continues over as many pages as needed. */
@Component
public class PdfStatementRenderer {

    private static final float MARGIN = 48f;
    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float RIGHT = PAGE_WIDTH - MARGIN;
    private static final float ROW_HEIGHT = 30f;

    // Column positions.
    private static final float COL_DATE = MARGIN;
    private static final float COL_DESCRIPTION = MARGIN + 74f;
    private static final float COL_AMOUNT_RIGHT = RIGHT - 96f;
    private static final float DESCRIPTION_WIDTH = COL_AMOUNT_RIGHT - COL_DESCRIPTION - 90f;

    private static final Color INK = new Color(0x15, 0x1B, 0x1A);
    private static final Color MUTED = new Color(0x6B, 0x72, 0x70);
    private static final Color RULE = new Color(0xE3, 0xE5, 0xE1);
    private static final Color BRAND = new Color(0x0F, 0x5F, 0x4C);
    private static final Color PANEL = new Color(0xF5, 0xF6, 0xF2);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm z", Locale.ENGLISH);

    public byte[] render(Statement statement) {
        try (PDDocument document = new PDDocument()) {
            PDDocumentInformation info = document.getDocumentInformation();
            info.setTitle("Account statement " + statement.accountNumber());
            info.setAuthor("CoreLedger");

            Writer writer = new Writer(document);
            writer.newPage();
            writer.drawHeader(statement);
            writer.drawSummary(statement);
            writer.drawTableHeader();
            if (statement.lines().isEmpty()) {
                writer.text(writer.regular, 10, MUTED, COL_DESCRIPTION, writer.y - 18, "No activity in this period.");
            }
            for (ActivityDto line : statement.lines()) {
                if (writer.y - ROW_HEIGHT < MARGIN + 30) {
                    writer.newPage();
                    writer.drawTableHeader();
                }
                writer.drawRow(statement, line);
            }
            writer.close();
            writer.drawFooters(statement);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Keeps track of the current page and vertical position while drawing. */
    private static final class Writer {

        private final PDDocument document;
        private final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        private final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private PDPageContentStream stream;
        private float y;

        Writer(PDDocument document) {
            this.document = document;
        }

        void newPage() throws IOException {
            close();
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = PAGE_HEIGHT - MARGIN;
        }

        void close() throws IOException {
            if (stream != null) {
                stream.close();
                stream = null;
            }
        }

        void drawHeader(Statement s) throws IOException {
            // Brand mark: a small square plus the name.
            rect(MARGIN, y - 14, 14, 14, BRAND);
            text(bold, 15, INK, MARGIN + 22, y - 12, "CoreLedger");
            textRight(bold, 15, INK, RIGHT, y - 12, "Account statement");
            textRight(
                    regular, 9.5f, MUTED, RIGHT, y - 27, "%s - %s".formatted(DAY.format(s.from()), DAY.format(s.to())));
            y -= 52;
            line(MARGIN, y, RIGHT, y, RULE);
            y -= 22;

            label(MARGIN, y, "Account holder");
            label(MARGIN + 190, y, "Account");
            label(MARGIN + 380, y, "Account number");
            y -= 15;
            text(bold, 10.5f, INK, MARGIN, y, s.holderName());
            text(bold, 10.5f, INK, MARGIN + 190, y, s.accountName() + " (" + s.currency() + ")");
            text(bold, 10.5f, INK, MARGIN + 380, y, AccountNumbers.format(s.accountNumber()));
            y -= 30;
        }

        void drawSummary(Statement s) throws IOException {
            float height = 52;
            rect(MARGIN, y - height, RIGHT - MARGIN, height, PANEL);
            float columnWidth = (RIGHT - MARGIN) / 4;
            String[][] cells = {
                {"Opening balance", money(s.openingBalance())},
                {"Money in", money(s.totalIn())},
                {"Money out", money(s.totalOut())},
                {"Closing balance", money(s.closingBalance())}
            };
            for (int i = 0; i < cells.length; i++) {
                float x = MARGIN + 14 + i * columnWidth;
                label(x, y - 18, cells[i][0]);
                text(bold, 12, i == 3 ? BRAND : INK, x, y - 36, cells[i][1]);
            }
            y -= height + 28;
        }

        void drawTableHeader() throws IOException {
            label(COL_DATE, y, "Date");
            label(COL_DESCRIPTION, y, "Description");
            labelRight(COL_AMOUNT_RIGHT, y, "Amount");
            labelRight(RIGHT, y, "Balance");
            y -= 8;
            line(MARGIN, y, RIGHT, y, INK);
        }

        void drawRow(Statement s, ActivityDto line) throws IOException {
            float top = y;
            String day = DAY.format(line.createdAt().atZone(s.zone()));
            text(regular, 9.5f, INK, COL_DATE, top - 14, day);

            text(
                    regular,
                    9.5f,
                    INK,
                    COL_DESCRIPTION,
                    top - 14,
                    fit(regular, 9.5f, StatementText.title(line), DESCRIPTION_WIDTH));
            String detail = line.description() == null ? referenceOf(line) : line.description();
            text(regular, 8f, MUTED, COL_DESCRIPTION, top - 25, fit(regular, 8f, detail, DESCRIPTION_WIDTH));

            String amount = StatementText.amount(line.amount().amount());
            boolean incoming = !amount.startsWith("-");
            textRight(
                    regular, 9.5f, incoming ? BRAND : INK, COL_AMOUNT_RIGHT, top - 14, (incoming ? "+" : "") + amount);
            textRight(
                    regular,
                    9.5f,
                    INK,
                    RIGHT,
                    top - 14,
                    StatementText.amount(line.balanceAfter().amount()));

            y -= ROW_HEIGHT;
            line(MARGIN, y, RIGHT, y, RULE);
        }

        /** Adds "Page x of y" and a note to every page, once we know how many pages there are. */
        void drawFooters(Statement s) throws IOException {
            int total = document.getNumberOfPages();
            for (int i = 0; i < total; i++) {
                PDPage page = document.getPage(i);
                try (PDPageContentStream footer =
                        new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    stream = footer;
                    line(MARGIN, MARGIN, RIGHT, MARGIN, RULE);
                    text(
                            regular,
                            7.5f,
                            MUTED,
                            MARGIN,
                            MARGIN - 14,
                            "Generated %s. Balances are calculated from the double-entry ledger. Amounts in %s."
                                    .formatted(STAMP.format(s.generatedAt().atZone(s.zone())), s.currency()));
                    textRight(regular, 7.5f, MUTED, RIGHT, MARGIN - 14, "Page %d of %d".formatted(i + 1, total));
                }
            }
            stream = null;
        }

        private static String referenceOf(ActivityDto line) {
            return "Ref " + line.transactionId().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        }

        private static String money(Money money) {
            return StatementText.amount(money.toPlainString()) + " " + money.currencyCode();
        }

        private void label(float x, float baseline, String value) throws IOException {
            text(regular, 7.5f, MUTED, x, baseline, value.toUpperCase(Locale.ROOT));
        }

        private void labelRight(float right, float baseline, String value) throws IOException {
            textRight(regular, 7.5f, MUTED, right, baseline, value.toUpperCase(Locale.ROOT));
        }

        void text(PDFont font, float size, Color color, float x, float baseline, String value) throws IOException {
            stream.beginText();
            stream.setFont(font, size);
            stream.setNonStrokingColor(color);
            stream.newLineAtOffset(x, baseline);
            stream.showText(printable(font, value));
            stream.endText();
        }

        private void textRight(PDFont font, float size, Color color, float right, float baseline, String value)
                throws IOException {
            String safe = printable(font, value);
            text(font, size, color, right - width(font, size, safe), baseline, safe);
        }

        private void rect(float x, float yBottom, float width, float height, Color color) throws IOException {
            stream.setNonStrokingColor(color);
            stream.addRect(x, yBottom, width, height);
            stream.fill();
        }

        private void line(float x1, float y1, float x2, float y2, Color color) throws IOException {
            stream.setStrokingColor(color);
            stream.setLineWidth(0.6f);
            stream.moveTo(x1, y1);
            stream.lineTo(x2, y2);
            stream.stroke();
        }

        private static String fit(PDFont font, float size, String value, float maxWidth) throws IOException {
            String safe = printable(font, value);
            if (width(font, size, safe) <= maxWidth) {
                return safe;
            }
            String shortened = safe;
            while (!shortened.isEmpty() && width(font, size, shortened + "...") > maxWidth) {
                shortened = shortened.substring(0, shortened.length() - 1);
            }
            return shortened + "...";
        }

        private static float width(PDFont font, float size, String value) throws IOException {
            return font.getStringWidth(value) / 1000f * size;
        }

        /** The built-in PDF fonts only know Western European characters; anything else becomes "?". */
        private static String printable(PDFont font, String value) {
            if (value == null) {
                return "";
            }
            StringBuilder result = new StringBuilder(value.length());
            value.codePoints().forEach(codePoint -> {
                String character = new String(Character.toChars(codePoint));
                try {
                    font.encode(character);
                    result.append(character);
                } catch (IOException | IllegalArgumentException e) {
                    result.append('?');
                }
            });
            return result.toString();
        }
    }
}
