package dev.coreledger.ledger.request;

/** Where a "pay me" link stands. Expired links stay OPEN in the database and are shown as expired. */
public enum PaymentRequestStatus {
    OPEN,
    PAID,
    CANCELLED
}
