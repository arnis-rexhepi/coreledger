package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.account.Account;

/** One side of a money movement before it is written: "add this amount to this account". */
public record Posting(Account account, long amountMinor) {

    public static Posting debit(Account account, long amountMinor) {
        return new Posting(account, -amountMinor);
    }

    public static Posting credit(Account account, long amountMinor) {
        return new Posting(account, amountMinor);
    }
}
