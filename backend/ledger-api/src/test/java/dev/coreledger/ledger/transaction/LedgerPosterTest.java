package dev.coreledger.ledger.transaction;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.coreledger.ledger.account.Account;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LedgerPosterTest {

    private final Account eurA = Account.openForCustomer(UUID.randomUUID(), "A", "EUR", 0, Instant.now());
    private final Account eurB = Account.openForCustomer(UUID.randomUUID(), "B", "EUR", 0, Instant.now());
    private final Account usd = Account.openForCustomer(UUID.randomUUID(), "C", "USD", 0, Instant.now());

    @Test
    void acceptsPostingsThatSumToZero() {
        assertThatCode(() -> LedgerPoster.requireBalanced(List.of(Posting.debit(eurA, 500), Posting.credit(eurB, 500))))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsPostingsThatCreateMoney() {
        assertThatThrownBy(() ->
                        LedgerPoster.requireBalanced(List.of(Posting.debit(eurA, 500), Posting.credit(eurB, 501))))
                .hasMessageContaining("unbalanced");
    }

    @Test
    void eachCurrencyMustBalanceOnItsOwn() {
        // Balanced as plain numbers, but EUR and USD can't cancel each other out.
        assertThatThrownBy(
                        () -> LedgerPoster.requireBalanced(List.of(Posting.debit(eurA, 500), Posting.credit(usd, 500))))
                .hasMessageContaining("unbalanced");
    }

    @Test
    void needsAtLeastTwoPostings() {
        assertThatThrownBy(() -> LedgerPoster.requireBalanced(List.of(Posting.credit(eurA, 0))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
