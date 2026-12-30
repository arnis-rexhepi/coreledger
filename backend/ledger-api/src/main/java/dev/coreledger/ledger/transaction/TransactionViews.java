package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountKind;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import dev.coreledger.ledger.transaction.TransactionDtos.PartyDto;
import dev.coreledger.ledger.transaction.TransactionDtos.TransactionDto;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Turns transactions and ledger entries into API responses. Accounts and owner names for a whole
 * page are loaded in two queries, instead of two queries per row.
 */
@Component
public class TransactionViews {

    private final AccountRepository accounts;
    private final UserRepository users;

    public TransactionViews(AccountRepository accounts, UserRepository users) {
        this.accounts = accounts;
        this.users = users;
    }

    public TransactionDto transaction(LedgerTransaction transaction) {
        return transactions(List.of(transaction)).getFirst();
    }

    public List<TransactionDto> transactions(List<LedgerTransaction> list) {
        return transactions(list, owner -> true);
    }

    /**
     * Transactions as seen by a viewer who may only see some customers in full. For everyone else
     * the holder is shortened to a first name and initial, and text people typed is left out.
     */
    public List<TransactionDto> transactions(List<LedgerTransaction> list, Predicate<UUID> showsOwnerInFull) {
        Directory directory = load(
                list.stream()
                        .flatMap(t -> Stream.of(t.getSourceAccountId(), t.getDestinationAccountId()))
                        .toList(),
                showsOwnerInFull);
        return list.stream()
                .map(t -> {
                    boolean showText = directory.showsText(t.getSourceAccountId(), t.getDestinationAccountId());
                    return new TransactionDto(
                            t.getId(),
                            t.getType(),
                            t.getStatus(),
                            MoneyDto.of(t.amount()),
                            t.getCounterAmountMinor() == null
                                    ? null
                                    : MoneyDto.ofMinor(t.getCounterAmountMinor(), t.getCounterCurrency()),
                            t.getExchangeRate() == null
                                    ? null
                                    : t.getExchangeRate().stripTrailingZeros().toPlainString(),
                            directory.party(t.getSourceAccountId(), t.getDestinationAccountId()),
                            directory.party(t.getDestinationAccountId(), t.getSourceAccountId()),
                            showText ? t.getDescription() : null,
                            t.getFlagReason(),
                            showText ? t.getReviewNote() : null,
                            t.getCreatedAt(),
                            t.getCompletedAt(),
                            t.getReviewedAt());
                })
                .toList();
    }

    /** History lines for one account. The counterparty is whichever side is not this account. */
    public List<ActivityDto> activity(UUID accountId, List<ActivityRow> rows) {
        Directory directory = load(
                rows.stream()
                        .flatMap(row -> Stream.of(row.sourceAccountId(), row.destinationAccountId()))
                        .toList(),
                owner -> true);
        return rows.stream()
                .map(row -> {
                    UUID other = accountId.equals(row.sourceAccountId())
                            ? row.destinationAccountId()
                            : row.sourceAccountId();
                    return new ActivityDto(
                            row.entryId(),
                            row.transactionId(),
                            row.type(),
                            row.status(),
                            MoneyDto.ofMinor(row.amountMinor(), row.currency()),
                            MoneyDto.ofMinor(row.balanceAfterMinor(), row.currency()),
                            row.description(),
                            directory.party(other, accountId),
                            row.flagReason(),
                            row.createdAt());
                })
                .toList();
    }

    private Directory load(Collection<UUID> accountIds, Predicate<UUID> showsOwnerInFull) {
        Set<UUID> ids = accountIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, Account> byId =
                accounts.findAllById(ids).stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        Set<UUID> ownerIds = byId.values().stream()
                .map(Account::getCustomerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names =
                users.findAllById(ownerIds).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return new Directory(byId, names, showsOwnerInFull);
    }

    private record Directory(Map<UUID, Account> accounts, Map<UUID, String> names, Predicate<UUID> showsOwnerInFull) {

        /** Typed text (a payment reference, a review note) is shown when any customer side may be seen. */
        boolean showsText(UUID sourceId, UUID destinationId) {
            return Stream.of(sourceId, destinationId)
                    .map(id -> id == null ? null : accounts.get(id))
                    .filter(account -> account != null && account.getCustomerId() != null)
                    .anyMatch(account -> showsOwnerInFull.test(account.getCustomerId()));
        }

        /**
         * Describes {@code accountId} as seen from the other side of the same transaction. The
         * account's own name ("Savings") is private to its owner, so it is only included when both
         * sides belong to the same customer.
         */
        PartyDto party(UUID accountId, UUID otherSideId) {
            Account account = accountId == null ? null : accounts.get(accountId);
            if (account == null) {
                return null;
            }
            Account otherSide = otherSideId == null ? null : accounts.get(otherSideId);
            boolean sameOwner = otherSide != null
                    && account.getCustomerId() != null
                    && account.getCustomerId().equals(otherSide.getCustomerId());
            if (account.getKind() == AccountKind.SYSTEM) {
                String label = switch (account.getSystemRole()) {
                    case CASH -> "Cash";
                    case FX -> "Currency exchange";
                    case SUSPENSE -> "Held for review";
                    case CARD -> "Card";
                };
                return new PartyDto(null, null, null, label);
            }
            String holder = names.getOrDefault(account.getCustomerId(), "");
            boolean inFull = showsOwnerInFull.test(account.getCustomerId());
            return new PartyDto(
                    account.getId(),
                    account.getAccountNumber(),
                    inFull ? holder : AccountService.shortenName(holder),
                    sameOwner && inFull ? account.getName() : null);
        }
    }
}
