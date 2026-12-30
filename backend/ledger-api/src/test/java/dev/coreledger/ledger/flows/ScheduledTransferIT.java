package dev.coreledger.ledger.flows;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.config.BankClock;
import dev.coreledger.ledger.schedule.Frequency;
import dev.coreledger.ledger.schedule.ScheduleStatus;
import dev.coreledger.ledger.schedule.ScheduledTransferDto;
import dev.coreledger.ledger.schedule.ScheduledTransferRepository;
import dev.coreledger.ledger.schedule.ScheduledTransferRequest;
import dev.coreledger.ledger.schedule.ScheduledTransferRunner;
import dev.coreledger.ledger.schedule.ScheduledTransferService;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.LedgerAssertions;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Scheduled transfers run on their dates, exactly once, and failures skip to the next date. */
@IntegrationTest
class ScheduledTransferIT {

    @Autowired
    Fixtures fixtures;

    @Autowired
    ScheduledTransferService service;

    @Autowired
    ScheduledTransferRunner runner;

    @Autowired
    ScheduledTransferRepository repository;

    @Autowired
    BankClock clock;

    @Autowired
    LedgerAssertions ledger;

    @Autowired
    JdbcClient jdbc;

    @Test
    void monthlyTransferRunsOncePerMonth() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AuthenticatedUser ben = fixtures.customer("Ben");
        AccountDto from = fixtures.fundedAccount(ana, "EUR", "1000.00");
        AccountDto to = fixtures.account(ben, "EUR");
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        ScheduledTransferDto schedule = service.create(
                ana,
                new ScheduledTransferRequest(
                        from.id(), to.accountNumber(), "300.00", "Rent", Frequency.MONTHLY, today, null));

        runAt(today);
        runAt(today); // a second tick on the same day must not pay again
        assertThat(ledger.balance(to.id())).isEqualTo(30000);
        assertThat(repository.findById(schedule.id()).orElseThrow().getNextRunDate())
                .isEqualTo(today.plusMonths(1));

        runAt(today.plusMonths(1));
        assertThat(ledger.balance(to.id())).isEqualTo(60000);
        ledger.assertBooksBalance(from.id(), to.id());
    }

    @Test
    void aFailedRunIsRecordedAndSkipped() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AuthenticatedUser ben = fixtures.customer("Ben");
        AccountDto from = fixtures.fundedAccount(ana, "EUR", "50.00");
        AccountDto to = fixtures.account(ben, "EUR");
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        ScheduledTransferDto schedule = service.create(
                ana,
                new ScheduledTransferRequest(
                        from.id(), to.accountNumber(), "80.00", null, Frequency.WEEKLY, today, null));
        runAt(today);

        var stored = repository.findById(schedule.id()).orElseThrow();
        assertThat(stored.getLastFailureReason()).contains("Not enough money");
        assertThat(stored.getNextRunDate()).isEqualTo(today.plusWeeks(1));
        assertThat(ledger.balance(to.id())).isZero();
        Long failureEvents = jdbc.sql(
                        "select count(*) from outbox_events where event_type = 'ScheduledTransferFailed' and aggregate_id = :id")
                .param("id", schedule.id().toString())
                .query(Long.class)
                .single();
        assertThat(failureEvents).isEqualTo(1);
    }

    @Test
    void aOneOffTransferCompletesAfterItsSingleRun() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AccountDto from = fixtures.fundedAccount(ana, "EUR", "100.00");
        AccountDto savings = fixtures.account(ana, "EUR");
        LocalDate tomorrow = LocalDate.now(clock.withZone(ZoneOffset.UTC)).plusDays(1);

        ScheduledTransferDto schedule = service.create(
                ana,
                new ScheduledTransferRequest(
                        from.id(), savings.accountNumber(), "25.00", "Savings", Frequency.ONCE, tomorrow, null));
        runAt(tomorrow.minusDays(1));
        assertThat(ledger.balance(savings.id())).isZero();

        runAt(tomorrow);
        assertThat(ledger.balance(savings.id())).isEqualTo(2500);
        assertThat(repository.findById(schedule.id()).orElseThrow().getStatus()).isEqualTo(ScheduleStatus.COMPLETED);
    }

    private void runAt(LocalDate day) {
        clock.runAt(day.atTime(9, 0).toInstant(ZoneOffset.UTC), runner::runDue);
    }
}
