package dev.coreledger.ledger.risk;

import java.util.Optional;

/**
 * A rule that can flag a transaction for staff review. Returns a short, human-readable reason
 * when the transaction looks suspicious. New rules are added by creating another bean.
 */
public interface FraudRule {

    Optional<String> evaluate(FraudCheck check);
}
