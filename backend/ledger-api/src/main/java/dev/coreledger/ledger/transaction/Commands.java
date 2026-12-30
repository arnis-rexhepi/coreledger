package dev.coreledger.ledger.transaction;

import java.util.UUID;

/** Inputs for the money operations. Amounts stay strings until parsed against the account's currency. */
public final class Commands {

    private Commands() {}

    public record Deposit(UUID accountId, String amount, String description, String idempotencyKey) {}

    public record Withdrawal(UUID accountId, String amount, String description, String idempotencyKey) {}

    public record Transfer(
            UUID sourceAccountId,
            String destinationAccountNumber,
            String amount,
            String description,
            String idempotencyKey) {}

    public record Exchange(UUID sourceAccountId, UUID destinationAccountId, String amount, String idempotencyKey) {}
}
