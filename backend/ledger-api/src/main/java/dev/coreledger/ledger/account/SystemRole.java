package dev.coreledger.ledger.account;

/** What a bank-internal account is used for. There is one of each per currency. */
public enum SystemRole {
    /** The other side of deposits and withdrawals: money entering or leaving the bank. */
    CASH,
    /** Holds money from flagged transactions until staff approve or reject them. */
    SUSPENSE,
    /** The bank's position in each currency from customer exchanges. */
    FX,
    /** The other side of card top-ups: money paid in by card through the payment provider. */
    CARD
}
