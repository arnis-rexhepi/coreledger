package dev.coreledger.ledger.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.risk.FraudCheck;
import dev.coreledger.ledger.risk.LargeAmountRule;
import dev.coreledger.ledger.risk.VelocityRule;
import dev.coreledger.ledger.transaction.TransactionRepository;
import dev.coreledger.ledger.transaction.TransactionType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class FraudRulesTest {

    // Built from the real defaults, so the test doesn't break when unrelated settings are added.
    private final CoreLedgerProperties properties = new Binder(new MapConfigurationPropertySource(Map.of(
                    "coreledger.fraud.large-amount-threshold", "5000",
                    "coreledger.fraud.velocity-max-transactions", "5",
                    "coreledger.fraud.velocity-window", "10m")))
            .bindOrCreate("coreledger", CoreLedgerProperties.class);

    private final Account account = Account.openForCustomer(UUID.randomUUID(), "Main", "EUR", 1_000_000, Instant.now());

    @Test
    void largeAmountRuleFlagsAtTheThreshold() {
        LargeAmountRule rule = new LargeAmountRule(properties);
        assertThat(rule.evaluate(check("4999.99"))).isEmpty();
        assertThat(rule.evaluate(check("5000.00"))).isPresent();
    }

    @Test
    void velocityRuleFlagsTheSixthPaymentInTheWindow() {
        TransactionRepository repository = mock(TransactionRepository.class);
        VelocityRule rule = new VelocityRule(repository, properties);

        when(repository.countOutgoingSince(eq(account.getId()), any())).thenReturn(4L);
        assertThat(rule.evaluate(check("10.00"))).isEmpty();

        when(repository.countOutgoingSince(eq(account.getId()), any())).thenReturn(5L);
        assertThat(rule.evaluate(check("10.00"))).get().asString().contains("6 outgoing payments");
    }

    private FraudCheck check(String amount) {
        return new FraudCheck(
                account,
                Money.parsePositive(amount, java.util.Currency.getInstance("EUR")),
                TransactionType.TRANSFER,
                Instant.now());
    }
}
