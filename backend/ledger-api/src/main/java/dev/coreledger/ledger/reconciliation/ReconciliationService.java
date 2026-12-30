package dev.coreledger.ledger.reconciliation;

import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.Ids;
import dev.coreledger.ledger.reconciliation.ReconciliationReport.CurrencyTotal;
import dev.coreledger.ledger.reconciliation.ReconciliationReport.Mismatch;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Proves the books balance. Three independent checks:
 * <ol>
 *   <li>all entries in each currency add up to zero,</li>
 *   <li>the entries of every single transaction add up to zero, and</li>
 *   <li>every account's cached balance equals the sum of its entries.</li>
 * </ol>
 * The checks run in one REPEATABLE READ snapshot, so transfers happening at the same time
 * can't produce a false alarm.
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final JdbcClient jdbc;
    private final JsonMapper jsonMapper;
    private final AuditService audit;
    private final Clock clock;

    public ReconciliationService(JdbcClient jdbc, JsonMapper jsonMapper, AuditService audit, Clock clock) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Scheduled(cron = "${coreledger.reconciliation.cron:0 15 2 * * *}", zone = "${coreledger.bank-zone:UTC}")
    public void nightly() {
        ReconciliationReport report = run("nightly job");
        if (report.status() == ReconciliationReport.Status.MISMATCH) {
            log.error(
                    "Reconciliation found {} mismatches: {}",
                    report.mismatches().size(),
                    report.mismatches());
        }
    }

    /** Runs all checks, stores the result and returns it. */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ReconciliationReport run(String triggeredBy) {
        Instant started = clock.instant();
        List<Mismatch> mismatches = new ArrayList<>();

        List<CurrencyTotal> totals = jdbc.sql("""
                        select currency, coalesce(sum(amount_minor), 0) as total, count(*) as entries
                        from ledger_entries group by currency order by currency
                        """)
                .query((rs, _) ->
                        new CurrencyTotal(rs.getString("currency"), rs.getLong("total"), rs.getLong("entries")))
                .list();
        totals.stream()
                .filter(total -> total.totalMinor() != 0)
                .forEach(total -> mismatches.add(
                        new Mismatch("CURRENCY_NOT_ZERO", total.currency(), "0", Long.toString(total.totalMinor()))));

        jdbc.sql("""
                        select transaction_id, currency, sum(amount_minor) as total
                        from ledger_entries group by transaction_id, currency
                        having sum(amount_minor) <> 0
                        limit 100
                        """)
                .query((rs, _) -> new Mismatch(
                        "TRANSACTION_UNBALANCED",
                        rs.getString("transaction_id") + " " + rs.getString("currency"),
                        "0",
                        Long.toString(rs.getLong("total"))))
                .list()
                .forEach(mismatches::add);

        jdbc.sql("""
                        select a.account_number, a.balance_minor, coalesce(sum(e.amount_minor), 0) as ledger_total
                        from accounts a left join ledger_entries e on e.account_id = a.id
                        group by a.id, a.account_number, a.balance_minor
                        having a.balance_minor <> coalesce(sum(e.amount_minor), 0)
                        limit 100
                        """)
                .query((rs, _) -> new Mismatch(
                        "BALANCE_DRIFT",
                        rs.getString("account_number"),
                        Long.toString(rs.getLong("ledger_total")),
                        Long.toString(rs.getLong("balance_minor"))))
                .list()
                .forEach(mismatches::add);

        long entries = totals.stream().mapToLong(CurrencyTotal::entries).sum();
        long accounts =
                jdbc.sql("select count(*) from accounts").query(Long.class).single();
        ReconciliationReport report = new ReconciliationReport(
                Ids.newId(),
                started,
                clock.instant(),
                mismatches.isEmpty() ? ReconciliationReport.Status.BALANCED : ReconciliationReport.Status.MISMATCH,
                entries,
                accounts,
                totals,
                mismatches,
                triggeredBy);
        save(report);
        audit.record(
                AuditAction.RECONCILIATION_RUN,
                "RECONCILIATION",
                report.id(),
                Map.of("status", report.status().name(), "mismatches", mismatches.size()));
        return report;
    }

    @Transactional(readOnly = true)
    public List<ReconciliationReport> recent(int limit) {
        return jdbc.sql("select * from reconciliation_runs order by started_at desc limit :limit")
                .param("limit", limit)
                .query((rs, _) -> new ReconciliationReport(
                        rs.getObject("id", UUID.class),
                        rs.getTimestamp("started_at").toInstant(),
                        rs.getTimestamp("finished_at").toInstant(),
                        ReconciliationReport.Status.valueOf(rs.getString("status")),
                        rs.getLong("entries_checked"),
                        rs.getLong("accounts_checked"),
                        jsonMapper.readValue(
                                rs.getString("currency_totals"), new TypeReference<List<CurrencyTotal>>() {}),
                        jsonMapper.readValue(rs.getString("mismatches"), new TypeReference<List<Mismatch>>() {}),
                        rs.getString("triggered_by")))
                .list();
    }

    @Transactional(readOnly = true)
    public Optional<ReconciliationReport> latest() {
        return recent(1).stream().findFirst();
    }

    private void save(ReconciliationReport report) {
        jdbc.sql("""
                        insert into reconciliation_runs
                            (id, started_at, finished_at, status, entries_checked, accounts_checked,
                             currency_totals, mismatches, triggered_by)
                        values (:id, :started, :finished, :status, :entries, :accounts,
                                cast(:totals as jsonb), cast(:mismatches as jsonb), :triggeredBy)
                        """)
                .param("id", report.id())
                .param("started", Timestamp.from(report.startedAt()))
                .param("finished", Timestamp.from(report.finishedAt()))
                .param("status", report.status().name())
                .param("entries", report.entriesChecked())
                .param("accounts", report.accountsChecked())
                .param("totals", jsonMapper.writeValueAsString(report.currencyTotals()))
                .param("mismatches", jsonMapper.writeValueAsString(report.mismatches()))
                .param("triggeredBy", report.triggeredBy())
                .update();
    }
}
