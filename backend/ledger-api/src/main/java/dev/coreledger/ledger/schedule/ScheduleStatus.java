package dev.coreledger.ledger.schedule;

/** ACTIVE schedules still have runs ahead; COMPLETED and CANCELLED ones never run again. */
public enum ScheduleStatus {
    ACTIVE,
    COMPLETED,
    CANCELLED
}
