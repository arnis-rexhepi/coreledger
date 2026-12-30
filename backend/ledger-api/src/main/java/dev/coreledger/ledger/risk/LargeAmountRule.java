package dev.coreledger.ledger.risk;

import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Flags a single transaction at or above a configured amount. */
@Component
public class LargeAmountRule implements FraudRule {

    private final BigDecimal threshold;

    public LargeAmountRule(CoreLedgerProperties properties) {
        this.threshold = properties.fraud().largeAmountThreshold();
    }

    @Override
    public Optional<String> evaluate(FraudCheck check) {
        Money limit = Money.fromDecimal(threshold, check.amount().currency(), RoundingMode.HALF_EVEN);
        if (check.amount().minorUnits() >= limit.minorUnits()) {
            return Optional.of("Large amount: %s is at or above %s".formatted(check.amount(), limit));
        }
        return Optional.empty();
    }
}
