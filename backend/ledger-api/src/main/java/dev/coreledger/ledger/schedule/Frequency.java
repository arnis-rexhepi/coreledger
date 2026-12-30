package dev.coreledger.ledger.schedule;

import java.time.LocalDate;

/** How often a scheduled transfer repeats. */
public enum Frequency {
    ONCE,
    DAILY,
    WEEKLY,
    MONTHLY;

    /**
     * The date of the n-th run (0 = first). Always counted from the start date, not from the
     * previous run: a monthly transfer starting Jan 31 runs Feb 28, then Mar 31, not Mar 28.
     */
    public LocalDate occurrence(LocalDate start, int index) {
        return switch (this) {
            case ONCE -> start;
            case DAILY -> start.plusDays(index);
            case WEEKLY -> start.plusWeeks(index);
            case MONTHLY -> start.plusMonths(index);
        };
    }
}
