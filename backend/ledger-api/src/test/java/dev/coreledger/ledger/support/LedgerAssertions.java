package dev.coreledger.ledger.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Checks the ledger invariants directly in SQL, independent of the application code. */
@TestComponent
public class LedgerAssertions {

    private final JdbcClient jdbc;

    public LedgerAssertions(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long balance(UUID accountId) {
        return jdbc.sql("select balance_minor from accounts where id = :id")
                .param("id", accountId)
                .query(Long.class)
                .single();
    }

    public long sumOfEntries(UUID accountId) {
        return jdbc.sql("select coalesce(sum(amount_minor), 0) from ledger_entries where account_id = :id")
                .param("id", accountId)
                .query(Long.class)
                .single();
    }

    /** The cached balance equals the sum of entries, and every currency in the whole ledger sums to zero. */
    public void assertBooksBalance(UUID... accountIds) {
        for (UUID id : accountIds) {
            assertThat(balance(id)).as("cached balance of %s", id).isEqualTo(sumOfEntries(id));
        }
        Long unbalancedCurrencies = jdbc.sql(
                        "select count(*) from (select currency from ledger_entries group by currency having sum(amount_minor) <> 0) c")
                .query(Long.class)
                .single();
        assertThat(unbalancedCurrencies)
                .as("currencies whose entries don't sum to zero")
                .isZero();
    }
}
