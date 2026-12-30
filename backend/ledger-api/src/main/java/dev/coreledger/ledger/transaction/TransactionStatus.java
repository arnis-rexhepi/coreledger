package dev.coreledger.ledger.transaction;

/** Where a transaction is in its life. A held transaction's money sits in the SUSPENSE account until reviewed. */
public enum TransactionStatus {
    COMPLETED,
    PENDING_REVIEW,
    REJECTED
}
