package dev.coreledger.ledger.statement;

import java.awt.Color;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.jspecify.annotations.Nullable;

/**
 * Drawing helpers and brand colours shared by the PDF receipt and statement, so both documents
 * look the same. The colours match the web app's ink, cobalt and money-in green.
 */
class PdfPen {

    static final Color INK = new Color(0x11, 0x13, 0x18);
    static final Color MUTED = new Color(0x6B, 0x70, 0x80);
    static final Color RULE = new Color(0xE8, 0xE9, 0xED);
    static final Color BRAND = new Color(0x2F, 0x5B, 0xEA);
    static final Color CREDIT = new Color(0x1F, 0x8A, 0x5A);
    static final Color WARNING = new Color(0x9A, 0x5A, 0x00);
    static final Color DANGER = new Color(0xC8, 0x32, 0x2B);

    static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm z", Locale.ENGLISH);

    // A font object caches glyph widths, so each document gets its own instead of sharing one across threads.
    final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    /** The page being drawn on. A multi-page document points it at each new page in turn. */
    protected PDPageContentStream stream;

    PdfPen(PDPageContentStream stream) {
        this.stream = stream;
    }

    /** An amount such as "-1234.5" EUR written as "-1,234.50 EUR". */
    static String money(String amount, String currency) {
        return StatementText.amount(amount) + " " + currency;
    }

    void text(PDFont font, float size, Color color, float x, float baseline, String value) throws IOException {
        stream.beginText();
        stream.setFont(font, size);
        stream.setNonStrokingColor(color);
        stream.newLineAtOffset(x, baseline);
        stream.showText(printable(font, value));
        stream.endText();
    }

    void textRight(PDFont font, float size, Color color, float right, float baseline, String value) throws IOException {
        String safe = printable(font, value);
        text(font, size, color, right - width(font, size, safe), baseline, safe);
    }

    void rect(float x, float yBottom, float width, float height, Color color) throws IOException {
        stream.setNonStrokingColor(color);
        stream.addRect(x, yBottom, width, height);
        stream.fill();
    }

    void line(float x1, float y1, float x2, float y2, Color color) throws IOException {
        stream.setStrokingColor(color);
        stream.setLineWidth(0.6f);
        stream.moveTo(x1, y1);
        stream.lineTo(x2, y2);
        stream.stroke();
    }

    /** Shortens text with "..." so it fits in {@code maxWidth} points. */
    static String fit(PDFont font, float size, String value, float maxWidth) throws IOException {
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

    // The built-in PDF fonts only know Western European characters; anything else becomes "?".
    private static String printable(PDFont font, @Nullable String value) {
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
