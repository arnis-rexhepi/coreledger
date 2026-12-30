package dev.coreledger.ledger.transaction;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place that writes ledger entries. It checks the postings balance, updates each
 * account's cached balance and writes one entry per posting, all in the caller's transaction.
 */
@Component
public class LedgerPoster {

    private final LedgerEntryRepository entries;
    private final Clock clock;

    public LedgerPoster(LedgerEntryRepository entries, Clock clock) {
        this.entries = entries;
        this.clock = clock;
    }

    /**
     * Posts balanced entries for a transaction. The accounts must already be locked by the caller.
     * The database checks the balance again at commit, so a bug here can't unbalance the books.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void post(LedgerTransaction transaction, List<Posting> postings) {
        requireBalanced(postings);
        Instant now = clock.instant();
        List<LedgerEntry> newEntries = new ArrayList<>(postings.size());
        for (Posting posting : postings) {
            posting.account().applyEntry(posting.amountMinor(), now);
            newEntries.add(new LedgerEntry(
                    transaction.getId(),
                    posting.account().getId(),
                    posting.amountMinor(),
                    posting.account().getCurrency(),
                    posting.account().getBalanceMinor(),
                    now));
        }
        entries.saveAll(newEntries);
    }

    /** Every currency must add up to exactly zero: money is only ever moved, never created or lost. */
    static void requireBalanced(List<Posting> postings) {
        if (postings.size() < 2) {
            throw new IllegalArgumentException("A transaction needs at least two postings");
        }
        Map<String, Long> totals = new TreeMap<>();
        for (Posting posting : postings) {
            if (posting.amountMinor() == 0) {
                throw new IllegalArgumentException("Postings must not be zero");
            }
            totals.merge(posting.account().getCurrency(), posting.amountMinor(), Math::addExact);
        }
        totals.forEach((currency, total) -> {
            if (total != 0) {
                throw new IllegalStateException("Postings are unbalanced in " + currency + " by " + total);
            }
        });
    }
}
