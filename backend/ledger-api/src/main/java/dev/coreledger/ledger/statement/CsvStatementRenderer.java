package dev.coreledger.ledger.statement;

import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Component;

/** Writes a statement as CSV, one row per ledger line, ready to open in a spreadsheet. */
@Component
public class CsvStatementRenderer {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final String[] HEADER = {
        "Date",
        "Description",
        "Counterparty",
        "Counterparty account",
        "Type",
        "Status",
        "Amount",
        "Currency",
        "Balance",
        "Transaction ID"
    };

    /** Renders the statement as UTF-8 CSV, one row per line of activity. */
    public byte[] render(Statement statement) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        // The byte order mark makes Excel open the file as UTF-8, so names with accents display correctly.
        bytes.writeBytes(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader(HEADER).get();
        try (Writer writer = new OutputStreamWriter(bytes, StandardCharsets.UTF_8);
                CSVPrinter printer = new CSVPrinter(writer, format)) {
            for (ActivityDto line : statement.lines()) {
                printer.printRecord(
                        line.createdAt().atZone(statement.zone()).format(TIMESTAMP),
                        safe(StatementText.title(line)
                                + (line.description() == null ? "" : " - " + line.description())),
                        safe(
                                line.counterparty() == null
                                        ? ""
                                        : nullToEmpty(line.counterparty().holderName())),
                        safe(
                                line.counterparty() == null
                                        ? ""
                                        : nullToEmpty(line.counterparty().accountNumber())),
                        line.type().name(),
                        line.status().name(),
                        line.amount().amount(),
                        line.amount().currency(),
                        line.balanceAfter().amount(),
                        line.transactionId().toString());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /**
     * Spreadsheets run cells starting with = + - @ as formulas. Text from users (like a transfer
     * description) is prefixed with a quote so it can never become a formula ("CSV injection").
     * Amounts are numbers we generate ourselves and don't need this.
     */
    static String safe(String text) {
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            return "'" + text;
        }
        return text;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
