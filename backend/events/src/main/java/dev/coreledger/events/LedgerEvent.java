package dev.coreledger.events;

/**
 * An event the ledger publishes for other systems. Every event is about one aggregate
 * (an account or a transaction), and its id is used as the Kafka key so events for the
 * same aggregate stay in order.
 */
public sealed interface LedgerEvent
        permits AccountOpened,
                AccountStatusChanged,
                TransactionCompleted,
                TransactionHeld,
                TransactionReviewed,
                ScheduledTransferFailed {

    /** The id of the account or transaction this event is about. */
    String aggregateId();
}
