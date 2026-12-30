package dev.coreledger.ledger.account;

/**
 * What a sender sees before paying someone: enough to confirm the right person, but with the
 * surname shortened so the endpoint can't be used to collect full names.
 */
public record AccountLookupDto(String accountNumber, String holderName, String currency, boolean canReceive) {}
