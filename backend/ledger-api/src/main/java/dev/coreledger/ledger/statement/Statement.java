package dev.coreledger.ledger.statement;

import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** Everything printed on a statement: header data, opening and closing balance and the lines in between. */
public record Statement(
        String holderName,
        String accountName,
        String accountNumber,
        String currency,
        LocalDate from,
        LocalDate to,
        ZoneId zone,
        Money openingBalance,
        Money closingBalance,
        Money totalIn,
        Money totalOut,
        List<ActivityDto> lines,
        Instant generatedAt) {}
