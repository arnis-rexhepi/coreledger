package dev.coreledger.ledger.operations;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.bootstrap.DemoReset;
import dev.coreledger.ledger.config.BankClock;
import dev.coreledger.ledger.reconciliation.ReconciliationService;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

/** The demo reset removes what visitors created, brings the demo customers back and keeps staff. */
@IntegrationTest
@TestPropertySource(
        properties = {
            "coreledger.bootstrap.demo-data=true",
            "coreledger.bootstrap.demo-password=demo-password-123",
            "coreledger.bootstrap.demo-staff-totp-secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP",
            "coreledger.bootstrap.admin-email=owner@example.com",
            "coreledger.bootstrap.admin-password=owner-password-123"
        })
class DemoResetIT {

    @Autowired
    DemoReset reset;

    @Autowired
    Fixtures fixtures;

    @Autowired
    UserRepository users;

    @Autowired
    ReconciliationService reconciliation;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    BankClock clock;

    @Test
    void resetRemovesVisitorDataAndSeedsTheDemoAgain() {
        long demoCustomers = users.countByRole(Role.CUSTOMER);
        assertThat(demoCustomers).isPositive();
        var visitor = fixtures.customer("Visitor");
        fixtures.fundedAccount(visitor, "EUR", "50.00");

        reset.run("test");

        assertThat(users.findById(visitor.id())).isEmpty();
        assertThat(users.countByRole(Role.CUSTOMER)).isEqualTo(demoCustomers);
        assertThat(users.findByEmail("owner@example.com")).isPresent();
        assertThat(users.findByEmail("riley.morgan@example.com"))
                .hasValueSatisfying(staff -> assertThat(staff.hasTwoFactor()).isTrue());
        assertThat(reconciliation.run("test").mismatches()).isEmpty();
        assertThat(jdbc.sql("select count(*) from audit_log where action = 'DEMO_RESET'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void aResetMissedWhileTheServerSleptRunsWhenItWakes() {
        jdbc.sql("delete from demo_state").update();

        // A new installation: the seeded data counts as the first reset, so nothing runs yet.
        assertThat(reset.catchUpIfMissed()).isFalse();
        assertThat(reset.lastResetAt()).isPresent();
        var visitor = fixtures.customer("Overnight Visitor");

        // Two days later the 03:00 runs were missed, so waking up catches up once.
        // PostgreSQL keeps microseconds, so compare at that precision (Linux clocks have nanoseconds).
        Instant twoDaysLater = clock.instant().plus(Duration.ofDays(2)).truncatedTo(ChronoUnit.MICROS);
        assertThat(clock.runAt(twoDaysLater, reset::catchUpIfMissed)).isTrue();
        assertThat(users.findById(visitor.id())).isEmpty();
        assertThat(reset.lastResetAt()).contains(twoDaysLater);
        assertThat(clock.runAt(twoDaysLater.plusSeconds(60), reset::catchUpIfMissed))
                .isFalse();

        jdbc.sql("delete from demo_state").update();
    }
}
