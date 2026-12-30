package dev.coreledger.ledger.bootstrap;

import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Puts the public demo back to its starting state: every customer, their money and their history
 * are removed, then the demo customers are created again. Staff accounts are kept.
 *
 * <p>This is the only code that removes ledger rows. The append-only triggers block UPDATE and
 * DELETE, but not TRUNCATE, which empties whole tables at once. A real bank would never do this;
 * it exists so visitors always find a tidy demo.
 */
@Service
public class DemoReset {

    private static final Logger log = LoggerFactory.getLogger(DemoReset.class);

    private final DemoDataSeeder seeder;
    private final JdbcClient jdbc;
    private final TransactionTemplate transactionTemplate;
    private final AuditService audit;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public DemoReset(
            DemoDataSeeder seeder,
            JdbcClient jdbc,
            TransactionTemplate transactionTemplate,
            AuditService audit,
            CoreLedgerProperties properties,
            Clock clock) {
        this.seeder = seeder;
        this.jdbc = jdbc;
        this.transactionTemplate = transactionTemplate;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
    }

    /** Wipes all customer data and seeds the demo again. Refused unless demo data is switched on. */
    public void run(String triggeredBy) {
        if (!seeder.isEnabled()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Demo data is not switched on for this installation.");
        }
        log.info("Resetting demo data ({})", triggeredBy);
        transactionTemplate.executeWithoutResult(_ -> {
            // One statement, so tables that point at each other are emptied together.
            jdbc.sql("""
                            truncate table ledger_entries, transactions, idempotency_keys, scheduled_transfers,
                                outbox_events, audit_log, reconciliation_runs, refresh_tokens, login_challenges,
                                payees, payment_requests, card_top_ups
                            """).update();
            jdbc.sql("delete from accounts where kind = 'CUSTOMER'").update();
            // The bank's own accounts stay, but with the entries gone their balances start at zero.
            jdbc.sql("update accounts set balance_minor = 0, updated_at = now() where kind = 'SYSTEM'")
                    .update();
            jdbc.sql("delete from users where role = 'CUSTOMER'").update();
            audit.record(AuditAction.DEMO_RESET, "SYSTEM", null, Map.of("triggeredBy", triggeredBy));
            recordResetAt(clock.instant());
        });
        seeder.ensureDemoStaff();
        seeder.seed();
    }

    /**
     * Runs the nightly reset now if one was due since the last reset, for example because the
     * server was asleep at that time. On a brand-new installation the freshly seeded data counts as
     * the first reset. Returns whether a reset ran.
     */
    public boolean catchUpIfMissed() {
        if (!seeder.isEnabled()) {
            return false;
        }
        Instant now = clock.instant();
        Optional<Instant> last = lastResetAt();
        if (last.isEmpty()) {
            recordResetAt(now);
            return false;
        }
        if (!missed(properties.demo().resetCron(), properties.bankZone(), last.get(), now)) {
            return false;
        }
        run("catch-up after the server was asleep");
        return true;
    }

    /** When the demo was last reset, if ever. */
    public Optional<Instant> lastResetAt() {
        return jdbc.sql("select last_reset_at from demo_state")
                .query(Instant.class)
                .optional();
    }

    /** True when the schedule had a reset due after {@code lastReset} and no later than {@code now}. */
    static boolean missed(String cron, ZoneId zone, Instant lastReset, Instant now) {
        ZonedDateTime due = CronExpression.parse(cron).next(lastReset.atZone(zone));
        return due != null && !due.toInstant().isAfter(now);
    }

    private void recordResetAt(Instant moment) {
        jdbc.sql("""
                        insert into demo_state (id, last_reset_at) values (true, :at)
                        on conflict (id) do update set last_reset_at = excluded.last_reset_at
                        """).param("at", Timestamp.from(moment)).update();
    }
}
