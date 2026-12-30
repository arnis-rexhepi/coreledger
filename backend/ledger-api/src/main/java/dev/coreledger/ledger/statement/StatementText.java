package dev.coreledger.ledger.statement;

import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import dev.coreledger.ledger.transaction.TransactionDtos.PartyDto;
import dev.coreledger.ledger.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Wording shared by the PDF and CSV statements, so both describe a line the same way. */
final class StatementText {

    private StatementText() {}

    /** A short title for a line, like "Transfer from Ana Lopez" or "Cash withdrawal". */
    static String title(ActivityDto line) {
        boolean incoming = line.amount().amount().charAt(0) != '-';
        PartyDto other = line.counterparty();
        String name = other == null
                ? ""
                : other.holderName() != null && !other.holderName().isBlank() ? other.holderName() : other.label();
        String title = switch (line.type()) {
            case DEPOSIT -> "Card".equals(name) ? "Card top-up" : "Cash deposit";
            case WITHDRAWAL -> "Cash withdrawal";
            case EXCHANGE -> incoming ? "Exchange in" : "Exchange out";
            case TRANSFER -> (incoming ? "Transfer from " : "Transfer to ") + name;
        };
        if (line.status() == TransactionStatus.REJECTED && incoming) {
            return "Returned: "
                    + title.replace("Transfer from", "transfer to").replace("Cash withdrawal", "cash withdrawal");
        }
        if (line.status() == TransactionStatus.PENDING_REVIEW) {
            return title + " (held for review)";
        }
        return title;
    }

    /** Formats a decimal string like "-1234.5" as "-1,234.50". */
    static String amount(String decimal) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return format.format(new BigDecimal(decimal));
    }
}
