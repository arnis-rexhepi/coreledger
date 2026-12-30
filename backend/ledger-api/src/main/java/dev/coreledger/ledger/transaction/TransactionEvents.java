package dev.coreledger.ledger.transaction;

import dev.coreledger.events.TransactionCompleted;
import dev.coreledger.events.TransactionHeld;
import dev.coreledger.events.TransactionReviewed;
import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountKind;
import dev.coreledger.ledger.common.money.Money;
import java.time.Instant;

/** Builds event payloads from transactions. */
final class TransactionEvents {

    private TransactionEvents() {}

    static TransactionCompleted completed(LedgerTransaction transaction, Account source, Account destination) {
        Long received = transaction.getCounterAmountMinor();
        return new TransactionCompleted(
                transaction.getId(),
                transaction.getType().name(),
                transaction.amount().toPlainString(),
                transaction.getCurrency(),
                party(source),
                party(destination),
                transaction.getDescription(),
                transaction.getCompletedAt(),
                received == null
                        ? null
                        : Money.ofMinor(received, transaction.getCounterCurrency())
                                .toPlainString(),
                received == null ? null : transaction.getCounterCurrency(),
                origin(transaction, source, destination));
    }

    // Deposits and withdrawals have the bank on one side; name which of its accounts it was.
    private static String origin(LedgerTransaction transaction, Account source, Account destination) {
        Account bankSide = switch (transaction.getType()) {
            case DEPOSIT -> source;
            case WITHDRAWAL -> destination;
            default -> null;
        };
        return bankSide == null || bankSide.getSystemRole() == null
                ? null
                : bankSide.getSystemRole().name();
    }

    static TransactionHeld held(LedgerTransaction transaction, Account source, Instant now) {
        return new TransactionHeld(
                transaction.getId(),
                transaction.getType().name(),
                transaction.amount().toPlainString(),
                transaction.getCurrency(),
                source.getId(),
                source.getCustomerId(),
                transaction.getFlagReason(),
                now);
    }

    static TransactionReviewed reviewed(LedgerTransaction transaction, Account source) {
        return new TransactionReviewed(
                transaction.getId(),
                transaction.getStatus() == TransactionStatus.COMPLETED ? "APPROVED" : "REJECTED",
                transaction.amount().toPlainString(),
                transaction.getCurrency(),
                source.getCustomerId(),
                transaction.getReviewNote(),
                transaction.getReviewedAt());
    }

    // The bank's internal accounts are not shown to other systems as a party.
    private static TransactionCompleted.Party party(Account account) {
        if (account.getKind() == AccountKind.SYSTEM) {
            return null;
        }
        return new TransactionCompleted.Party(account.getId(), account.getAccountNumber(), account.getCustomerId());
    }
}
