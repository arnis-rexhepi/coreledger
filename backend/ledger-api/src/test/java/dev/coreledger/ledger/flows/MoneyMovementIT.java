package dev.coreledger.ledger.flows;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.idempotency.IdempotencyService.IdempotentResult;
import dev.coreledger.ledger.outbox.OutboxRepository;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.LedgerAssertions;
import dev.coreledger.ledger.transaction.Commands;
import dev.coreledger.ledger.transaction.LedgerEntryRepository;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.transaction.TransactionService;
import dev.coreledger.ledger.transaction.TransactionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The main money flows against a real database, checking balances and ledger entries. */
@IntegrationTest
class MoneyMovementIT {

    @Autowired
    Fixtures fixtures;

    @Autowired
    TransactionService transactionService;

    @Autowired
    AccountService accountService;

    @Autowired
    LedgerEntryRepository entries;

    @Autowired
    LedgerAssertions ledger;

    @Autowired
    OutboxRepository outbox;

    AuthenticatedUser ana;
    AuthenticatedUser ben;
    AccountDto anaEur;
    AccountDto benEur;

    @BeforeEach
    void setUp() {
        ana = fixtures.customer("Ana Lopez");
        ben = fixtures.customer("Ben Carter");
        anaEur = fixtures.fundedAccount(ana, "EUR", "500.00");
        benEur = fixtures.account(ben, "EUR");
    }

    @Test
    void transferMovesMoneyWithTwoBalancedEntries() {
        LedgerTransaction transfer = fixtures.transfer(ana, anaEur, benEur, "120.45");

        assertThat(transfer.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(ledger.balance(anaEur.id())).isEqualTo(37955);
        assertThat(ledger.balance(benEur.id())).isEqualTo(12045);
        var lines = entries.findByTransactionIdOrderById(transfer.getId());
        assertThat(lines).hasSize(2);
        assertThat(lines.stream().mapToLong(line -> line.getAmountMinor()).sum())
                .isZero();
        assertThat(lines.get(0).getBalanceAfterMinor()).isEqualTo(37955);
        ledger.assertBooksBalance(anaEur.id(), benEur.id());
    }

    @Test
    void refusesToOverdraw() {
        assertThatThrownBy(() -> fixtures.transfer(ana, anaEur, benEur, "500.01"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.INSUFFICIENT_FUNDS);
        assertThat(ledger.balance(anaEur.id())).isEqualTo(50000);
    }

    @Test
    void refusesTooManyDecimals() {
        assertThatThrownBy(() -> fixtures.transfer(ana, anaEur, benEur, "1.005"))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.INVALID_AMOUNT);
    }

    @Test
    void refusesAnotherCustomersAccountAsSource() {
        assertThatThrownBy(() -> fixtures.transfer(ben, anaEur, benEur, "10.00"))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void refusesCurrencyMismatch() {
        AccountDto benUsd = fixtures.account(ben, "USD");
        assertThatThrownBy(() -> fixtures.transfer(ana, anaEur, benUsd, "10.00"))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.CURRENCY_MISMATCH);
    }

    @Test
    void frozenAccountsCanNeitherSendNorReceive() {
        accountService.freeze(benEur.id(), "Suspicious login");

        assertThatThrownBy(() -> fixtures.transfer(ana, anaEur, benEur, "10.00"))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.ACCOUNT_NOT_ACTIVE);

        accountService.unfreeze(benEur.id(), "Customer verified");
        assertThat(fixtures.transfer(ana, anaEur, benEur, "10.00").getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void sameIdempotencyKeyReturnsTheFirstResultWithoutMovingMoneyAgain() {
        var command = new Commands.Transfer(anaEur.id(), benEur.accountNumber(), "25.00", "Lunch", "retry-key-123");

        IdempotentResult first = transactionService.transfer(ana, command);
        IdempotentResult second = transactionService.transfer(ana, command);

        assertThat(first.replayed()).isFalse();
        assertThat(second.replayed()).isTrue();
        assertThat(second.transaction().getId()).isEqualTo(first.transaction().getId());
        assertThat(ledger.balance(benEur.id())).isEqualTo(2500);
    }

    @Test
    void reusingAKeyForADifferentRequestIsRejected() {
        transactionService.transfer(
                ana, new Commands.Transfer(anaEur.id(), benEur.accountNumber(), "25.00", "Lunch", "reused-key-1"));

        assertThatThrownBy(() -> transactionService.transfer(
                        ana,
                        new Commands.Transfer(anaEur.id(), benEur.accountNumber(), "99.00", "Lunch", "reused-key-1")))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_REUSED);
        assertThat(ledger.balance(benEur.id())).isEqualTo(2500);
    }

    @Test
    void aFailedRequestDoesNotBurnItsIdempotencyKey() {
        var tooMuch = new Commands.Transfer(anaEur.id(), benEur.accountNumber(), "900.00", null, "retry-after-topup");
        assertThatThrownBy(() -> transactionService.transfer(ana, tooMuch)).isInstanceOf(ApiException.class);

        fixtures.deposit(ana, anaEur, "500.00");

        assertThat(transactionService.transfer(ana, tooMuch).replayed()).isFalse();
        assertThat(ledger.balance(benEur.id())).isEqualTo(90000);
    }

    @Test
    void exchangeConvertsWithBankersRoundingAndKeepsEachCurrencyBalanced() {
        AccountDto anaUsd = fixtures.account(ana, "USD");

        LedgerTransaction exchange = transactionService
                .exchange(ana, new Commands.Exchange(anaEur.id(), anaUsd.id(), "100.00", Fixtures.key()))
                .transaction();

        // 100.00 EUR * 1.0842 = 108.42 USD.
        assertThat(exchange.getCounterAmountMinor()).isEqualTo(10842);
        assertThat(ledger.balance(anaEur.id())).isEqualTo(40000);
        assertThat(ledger.balance(anaUsd.id())).isEqualTo(10842);
        ledger.assertBooksBalance(anaEur.id(), anaUsd.id());

        // The event tells consumers what arrived in the other currency, not just what left.
        assertThat(outbox.findAll())
                .filteredOn(
                        event -> event.getAggregateId().equals(exchange.getId().toString()))
                .singleElement()
                .satisfies(event -> assertThat(event.getPayload())
                        .containsPattern("\"receivedAmount\":\\s*\"108.42\"")
                        .containsPattern("\"receivedCurrency\":\\s*\"USD\""));
    }

    @Test
    void withdrawalTakesCashOut() {
        transactionService.withdraw(ana, new Commands.Withdrawal(anaEur.id(), "60.00", "ATM", Fixtures.key()));

        assertThat(ledger.balance(anaEur.id())).isEqualTo(44000);
        ledger.assertBooksBalance(anaEur.id());
    }
}
