package dev.coreledger.ledger.account;

/** Lifecycle of an account. Only ACTIVE accounts can send or receive money. */
public enum AccountStatus {
    ACTIVE,
    FROZEN,
    CLOSED
}
