package dev.coreledger.ledger.topup;

/** PENDING until the payment provider confirms; COMPLETED once the money is in the account. */
public enum CardTopUpStatus {
    PENDING,
    COMPLETED,
    FAILED
}
