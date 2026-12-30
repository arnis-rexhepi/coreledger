package dev.coreledger.ledger.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.IntegrationTest;
import dev.coreledger.ledger.support.LedgerAssertions;
import dev.coreledger.ledger.transaction.Commands;
import dev.coreledger.ledger.transaction.TransactionService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/**
 * Hundreds of requests hitting the same accounts at once. Proves there are no deadlocks,
 * no lost updates, no negative balances and no double payments.
 */
@IntegrationTest
@TestPropertySource(
        properties = {
            // Turn the fraud rules and limits out of the way so only concurrency is being tested.
            "coreledger.fraud.velocity-max-transactions=100000",
            "coreledger.fraud.large-amount-threshold=100000000",
            "coreledger.limits.default-daily-limit=100000000",
            "spring.datasource.hikari.maximum-pool-size=30"
        })
class ConcurrencyIT {

    @Autowired
    Fixtures fixtures;

    @Autowired
    TransactionService transactionService;

    @Autowired
    LedgerAssertions ledger;

    @Autowired
    CoreLedgerProperties properties;

    @Test
    void parallelTransfersInAllDirectionsKeepEveryBalanceExact() throws Exception {
        AuthenticatedUser owner = fixtures.customer("Busy Customer");
        List<AccountDto> accounts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            accounts.add(fixtures.fundedAccount(owner, "EUR", "1000.00"));
        }
        long totalBefore =
                accounts.stream().mapToLong(a -> ledger.balance(a.id())).sum();

        int transfers = 400;
        Random random = new Random(7);
        List<int[]> plan = new ArrayList<>();
        for (int i = 0; i < transfers; i++) {
            int from = random.nextInt(4);
            int to = (from + 1 + random.nextInt(3)) % 4;
            plan.add(new int[] {from, to, 1 + random.nextInt(5000)});
        }

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();
        Map<String, Integer> unexpected = new ConcurrentHashMap<>();
        runAllAtOnce(plan.size(), i -> {
            int[] step = plan.get(i);
            try {
                transactionService.transfer(
                        owner,
                        new Commands.Transfer(
                                accounts.get(step[0]).id(),
                                accounts.get(step[1]).accountNumber(),
                                "%d.%02d".formatted(step[2] / 100, step[2] % 100),
                                "load test",
                                Fixtures.key()));
                succeeded.incrementAndGet();
            } catch (ApiException e) {
                if (e.code() == ErrorCode.INSUFFICIENT_FUNDS) {
                    insufficient.incrementAndGet();
                } else {
                    unexpected.merge(e.code().name(), 1, Integer::sum);
                }
            } catch (RuntimeException e) {
                unexpected.merge(e.getClass().getSimpleName() + ": " + e.getMessage(), 1, Integer::sum);
            }
        });

        assertThat(unexpected)
                .as("errors other than insufficient funds (deadlocks, lost updates, ...)")
                .isEmpty();
        assertThat(succeeded.get() + insufficient.get()).isEqualTo(transfers);
        assertThat(succeeded.get()).isGreaterThan(transfers / 2);
        long totalAfter =
                accounts.stream().mapToLong(a -> ledger.balance(a.id())).sum();
        assertThat(totalAfter).as("money is neither created nor lost").isEqualTo(totalBefore);
        accounts.forEach(a -> assertThat(ledger.balance(a.id())).isNotNegative());
        ledger.assertBooksBalance(accounts.stream().map(AccountDto::id).toArray(java.util.UUID[]::new));
    }

    @Test
    void parallelWithdrawalsNeverOverdraw() throws Exception {
        AuthenticatedUser owner = fixtures.customer("Cash Customer");
        AccountDto account = fixtures.fundedAccount(owner, "EUR", "1000.00");

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        runAllAtOnce(60, _ -> {
            try {
                transactionService.withdraw(
                        owner, new Commands.Withdrawal(account.id(), "30.00", "ATM", Fixtures.key()));
                succeeded.incrementAndGet();
            } catch (ApiException e) {
                assertThat(e.code()).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS);
                refused.incrementAndGet();
            }
        });

        // 1000 / 30 = 33 withdrawals fit, leaving 10.00.
        assertThat(succeeded.get()).isEqualTo(33);
        assertThat(refused.get()).isEqualTo(27);
        assertThat(ledger.balance(account.id())).isEqualTo(1000);
        ledger.assertBooksBalance(account.id());
    }

    @Test
    void theSameRequestSentManyTimesAtOnceMovesMoneyOnce() throws Exception {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AuthenticatedUser ben = fixtures.customer("Ben");
        AccountDto from = fixtures.fundedAccount(ana, "EUR", "100.00");
        AccountDto to = fixtures.account(ben, "EUR");
        var command = new Commands.Transfer(from.id(), to.accountNumber(), "40.00", "double click", "double-click-key");

        Set<java.util.UUID> transactionIds = ConcurrentHashMap.newKeySet();
        AtomicInteger replays = new AtomicInteger();
        runAllAtOnce(25, _ -> {
            var result = transactionService.transfer(ana, command);
            transactionIds.add(result.transaction().getId());
            if (result.replayed()) {
                replays.incrementAndGet();
            }
        });

        assertThat(transactionIds).hasSize(1);
        assertThat(replays.get()).isEqualTo(24);
        assertThat(ledger.balance(to.id())).isEqualTo(4000);
        assertThat(ledger.balance(from.id())).isEqualTo(6000);
    }

    /** Starts all tasks on virtual threads and releases them at the same instant for maximum contention. */
    private static void runAllAtOnce(int count, ThrowingTask task) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(executor.submit(() -> {
                    start.await();
                    task.run(index);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }
    }

    @FunctionalInterface
    private interface ThrowingTask {
        void run(int index) throws Exception;
    }
}
