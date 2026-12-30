package dev.coreledger.ledger.risk;

import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.transaction.TransactionRepository;
import java.time.Duration;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Flags an account that sends many payments in a short time, a common sign of a taken-over account. */
@Component
public class VelocityRule implements FraudRule {

    private final TransactionRepository transactions;
    private final int maxTransactions;
    private final Duration window;

    public VelocityRule(TransactionRepository transactions, CoreLedgerProperties properties) {
        this.transactions = transactions;
        this.maxTransactions = properties.fraud().velocityMaxTransactions();
        this.window = properties.fraud().velocityWindow();
    }

    @Override
    public Optional<String> evaluate(FraudCheck check) {
        long recent = transactions.countOutgoingSince(
                check.source().getId(), check.now().minus(window));
        if (recent >= maxTransactions) {
            return Optional.of("High velocity: %d outgoing payments in the last %d minutes"
                    .formatted(recent + 1, window.toMinutes()));
        }
        return Optional.empty();
    }
}
