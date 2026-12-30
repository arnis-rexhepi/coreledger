package dev.coreledger.ledger.reconciliation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The result of one reconciliation run. */
public record ReconciliationReport(
        UUID id,
        Instant startedAt,
        Instant finishedAt,
        Status status,
        long entriesChecked,
        long accountsChecked,
        List<CurrencyTotal> currencyTotals,
        List<Mismatch> mismatches,
        @Nullable String triggeredBy) {

    public enum Status {
        BALANCED,
        MISMATCH
    }

    /** Sum of all ledger entries in one currency. Must be zero. */
    public record CurrencyTotal(String currency, long totalMinor, long entries) {}

    /** One problem found, e.g. an account whose cached balance differs from its entries. */
    public record Mismatch(String kind, String reference, String expected, String actual) {}
}
