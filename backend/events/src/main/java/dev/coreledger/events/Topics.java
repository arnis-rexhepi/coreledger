package dev.coreledger.events;

/** Kafka topic names. The version suffix lets us change a payload shape without breaking old consumers. */
public final class Topics {

    public static final String ACCOUNTS = "coreledger.accounts.v1";
    public static final String TRANSACTIONS = "coreledger.transactions.v1";

    private Topics() {}
}
