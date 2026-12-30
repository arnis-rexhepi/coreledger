package dev.coreledger.ledger.flows;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.reconciliation.ReconciliationReport;
import dev.coreledger.ledger.reconciliation.ReconciliationService;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.statement.StatementFormat;
import dev.coreledger.ledger.statement.StatementService;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Statements show the right numbers, and reconciliation notices when the books don't add up. */
@IntegrationTest
class StatementAndReconciliationIT {

    @Autowired
    Fixtures fixtures;

    @Autowired
    StatementService statements;

    @Autowired
    ReconciliationService reconciliation;

    @Autowired
    JdbcClient jdbc;

    @Test
    void csvStatementListsEveryLineWithRunningBalance() {
        AuthenticatedUser ana = fixtures.customer("Ana Lopez");
        AuthenticatedUser ben = fixtures.customer("Ben Carter");
        AccountDto anaEur = fixtures.fundedAccount(ana, "EUR", "200.00");
        AccountDto benEur = fixtures.account(ben, "EUR");
        fixtures.transfer(ana, anaEur, benEur, "45.50");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        var csv = statements.generate(ana, anaEur.id(), today, today, StatementFormat.CSV);
        String text = new String(csv.content(), StandardCharsets.UTF_8);

        assertThat(csv.fileName()).endsWith(".csv");
        assertThat(text.lines()).hasSize(3);
        assertThat(text)
                .contains("Cash deposit")
                .contains("Transfer to Ben Carter")
                .contains("-45.50")
                .contains("154.50");
    }

    @Test
    void pdfStatementIsAValidPdf() {
        AuthenticatedUser ana = fixtures.customer("Ana Lopez");
        AccountDto anaEur = fixtures.fundedAccount(ana, "EUR", "80.00");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        var pdf = statements.generate(ana, anaEur.id(), today.minusDays(30), today, StatementFormat.PDF);

        assertThat(new String(pdf.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.content().length).isGreaterThan(1000);
    }

    @Test
    void reconciliationPassesAndThenCatchesABalanceThatDrifted() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AccountDto account = fixtures.fundedAccount(ana, "EUR", "10.00");

        assertThat(reconciliation.run("test").status()).isEqualTo(ReconciliationReport.Status.BALANCED);

        jdbc.sql("update accounts set balance_minor = balance_minor + 1 where id = :id")
                .param("id", account.id())
                .update();
        try {
            ReconciliationReport report = reconciliation.run("test");
            assertThat(report.status()).isEqualTo(ReconciliationReport.Status.MISMATCH);
            assertThat(report.mismatches()).anySatisfy(m -> assertThat(m.kind()).isEqualTo("BALANCE_DRIFT"));
        } finally {
            jdbc.sql("update accounts set balance_minor = balance_minor - 1 where id = :id")
                    .param("id", account.id())
                    .update();
        }
    }
}
