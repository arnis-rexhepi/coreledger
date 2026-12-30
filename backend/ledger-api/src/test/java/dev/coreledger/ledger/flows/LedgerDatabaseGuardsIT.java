package dev.coreledger.ledger.flows;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import java.sql.Timestamp;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The database protects the books on its own, even against code that skips the application rules.
 * These tests write SQL directly to prove it.
 */
@IntegrationTest
class LedgerDatabaseGuardsIT {

    @Autowired
    Fixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Test
    void anUnbalancedTransactionIsRejectedAtCommit() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AccountDto account = fixtures.fundedAccount(ana, "EUR", "100.00");
        LedgerTransaction existing = fixtures.deposit(ana, account, "1.00");

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(_ -> jdbc.sql("""
                                insert into ledger_entries (transaction_id, account_id, amount_minor, currency, balance_after_minor, created_at)
                                values (:tx, :account, 500, 'EUR', 0, now())
                                """)
                        .param("tx", existing.getId())
                        .param("account", account.id())
                        .update()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("unbalanced");
    }

    @Test
    void ledgerEntriesCannotBeEdited() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        fixtures.fundedAccount(ana, "EUR", "100.00");

        assertThatThrownBy(() -> jdbc.sql("update ledger_entries set amount_minor = amount_minor * 2")
                        .update())
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("delete from ledger_entries").update())
                .hasMessageContaining("append-only");
    }

    @Test
    void auditLogCannotBeEdited() {
        // Opening an account writes an audit row, so there is something to try deleting.
        fixtures.account(fixtures.customer("Ana"), "EUR");

        assertThatThrownBy(() -> jdbc.sql("delete from audit_log").update()).hasMessageContaining("append-only");
    }

    @Test
    void aCustomerBalanceCanNeverGoNegative() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AccountDto account = fixtures.account(ana, "EUR");

        assertThatThrownBy(() -> jdbc.sql("update accounts set balance_minor = -1 where id = :id")
                        .param("id", account.id())
                        .update())
                .hasMessageContaining("accounts_no_overdraft_chk");
    }

    @Test
    void idempotencyKeysAreUniquePerUser() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        String insert =
                "insert into idempotency_keys (user_id, idempotency_key, request_hash, created_at) values (:u, 'same-key-1', 'h', :t)";
        jdbc.sql(insert)
                .param("u", ana.id())
                .param("t", Timestamp.from(Instant.now()))
                .update();

        assertThatThrownBy(() -> jdbc.sql(insert)
                        .param("u", ana.id())
                        .param("t", Timestamp.from(Instant.now()))
                        .update())
                .hasMessageContaining("duplicate key");
        // Another user may use the same key.
        jdbc.sql(insert)
                .param("u", fixtures.customer("Ben").id())
                .param("t", Timestamp.from(Instant.now()))
                .update();
    }
}
