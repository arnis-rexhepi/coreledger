package dev.coreledger.ledger.statement;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import dev.coreledger.ledger.transaction.TransactionDtos.PartyDto;
import dev.coreledger.ledger.transaction.TransactionStatus;
import dev.coreledger.ledger.transaction.TransactionType;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatementTextTest {

    @Test
    void aDepositSaysWhetherItCameByCardOrAsCash() {
        assertThat(StatementText.title(deposit("Card"))).isEqualTo("Card top-up");
        assertThat(StatementText.title(deposit("Cash"))).isEqualTo("Cash deposit");
    }

    private static ActivityDto deposit(String bankSide) {
        return new ActivityDto(
                1L,
                UUID.randomUUID(),
                TransactionType.DEPOSIT,
                TransactionStatus.COMPLETED,
                new MoneyDto("25.00", "EUR"),
                new MoneyDto("125.00", "EUR"),
                null,
                new PartyDto(null, null, null, bankSide),
                null,
                Instant.parse("2026-12-01T10:00:00Z"));
    }
}
