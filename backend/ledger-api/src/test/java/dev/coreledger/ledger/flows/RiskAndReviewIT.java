package dev.coreledger.ledger.flows;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.LedgerAssertions;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.transaction.ReviewService;
import dev.coreledger.ledger.transaction.TransactionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Daily limits, fraud holds and the staff review flow. */
@IntegrationTest
class RiskAndReviewIT {

    @Autowired
    Fixtures fixtures;

    @Autowired
    ReviewService reviewService;

    @Autowired
    AccountService accountService;

    @Autowired
    LedgerAssertions ledger;

    AuthenticatedUser ana;
    AuthenticatedUser ben;
    AuthenticatedUser staff;
    AccountDto anaEur;
    AccountDto benEur;

    @BeforeEach
    void setUp() {
        ana = fixtures.customer("Ana Lopez");
        ben = fixtures.customer("Ben Carter");
        staff = fixtures.admin();
        anaEur = fixtures.fundedAccount(ana, "EUR", "30000.00");
        benEur = fixtures.account(ben, "EUR");
    }

    @Test
    void largeTransferIsHeldAndTheMoneyParkedInSuspense() {
        LedgerTransaction held = fixtures.transfer(ana, anaEur, benEur, "6000.00");

        assertThat(held.getStatus()).isEqualTo(TransactionStatus.PENDING_REVIEW);
        assertThat(held.getFlagReason()).contains("Large amount");
        assertThat(ledger.balance(anaEur.id())).isEqualTo(2_400_000);
        assertThat(ledger.balance(benEur.id())).isZero();
        ledger.assertBooksBalance(anaEur.id(), benEur.id());
    }

    @Test
    void approvingReleasesTheMoneyToTheRecipient() {
        LedgerTransaction held = fixtures.transfer(ana, anaEur, benEur, "6000.00");

        LedgerTransaction approved = reviewService.approve(held.getId(), "Customer confirmed by phone", staff);

        assertThat(approved.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(ledger.balance(benEur.id())).isEqualTo(600_000);
        ledger.assertBooksBalance(anaEur.id(), benEur.id());
    }

    @Test
    void rejectingReturnsTheMoneyEvenIfTheSenderWasFrozenMeanwhile() {
        LedgerTransaction held = fixtures.transfer(ana, anaEur, benEur, "6000.00");
        accountService.freeze(anaEur.id(), "Under investigation");

        reviewService.reject(held.getId(), "Likely scam", staff);

        assertThat(ledger.balance(anaEur.id())).isEqualTo(3_000_000);
        assertThat(ledger.balance(benEur.id())).isZero();
        ledger.assertBooksBalance(anaEur.id(), benEur.id());
    }

    @Test
    void aTransactionCanOnlyBeReviewedOnce() {
        LedgerTransaction held = fixtures.transfer(ana, anaEur, benEur, "6000.00");
        reviewService.approve(held.getId(), "ok", staff);

        assertThatThrownBy(() -> reviewService.reject(held.getId(), "too late", staff))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.TRANSACTION_NOT_PENDING);
    }

    @Test
    void manyQuickPaymentsTriggerTheVelocityRule() {
        for (int i = 0; i < 5; i++) {
            assertThat(fixtures.transfer(ana, anaEur, benEur, "10.00").getStatus())
                    .isEqualTo(TransactionStatus.COMPLETED);
        }

        LedgerTransaction sixth = fixtures.transfer(ana, anaEur, benEur, "10.00");

        assertThat(sixth.getStatus()).isEqualTo(TransactionStatus.PENDING_REVIEW);
        assertThat(sixth.getFlagReason()).contains("High velocity");
    }

    @Test
    void dailyLimitCountsHeldMoneyAndRefusesTheExcess() {
        fixtures.transfer(ana, anaEur, benEur, "6000.00"); // held, but still counts toward today's limit
        fixtures.transfer(ana, anaEur, benEur, "3900.00");

        assertThatThrownBy(() -> fixtures.transfer(ana, anaEur, benEur, "100.01"))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.DAILY_LIMIT_EXCEEDED);
    }

    @Test
    void closingRequiresAnEmptyAccountWithNothingPending() {
        assertThatThrownBy(() -> accountService.close(anaEur.id(), "Customer request"))
                .extracting(e -> ((ApiException) e).code())
                .isEqualTo(ErrorCode.ACCOUNT_NOT_EMPTY);

        AccountDto empty = fixtures.account(ben, "GBP");
        assertThat(accountService.close(empty.id(), "Not needed").status().name())
                .isEqualTo("CLOSED");
    }
}
