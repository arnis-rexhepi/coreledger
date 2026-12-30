package dev.coreledger.ledger.risk;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.transaction.TransactionRepository;
import dev.coreledger.ledger.transaction.TransactionType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Checks outgoing money against the daily limit and the fraud rules. Both checks run while the
 * source account is locked, so parallel requests can't each pass the limit and together exceed it.
 */
@Service
public class RiskService {

    private final TransactionRepository transactions;
    private final List<FraudRule> rules;
    private final ZoneId bankZone;
    private final Clock clock;

    public RiskService(
            TransactionRepository transactions, List<FraudRule> rules, CoreLedgerProperties properties, Clock clock) {
        this.transactions = transactions;
        this.rules = rules;
        this.bankZone = properties.bankZone();
        this.clock = clock;
    }

    /** Throws if this amount would take the account over its daily outgoing limit. */
    public void checkDailyLimit(Account source, Money amount) {
        long spentToday = spentToday(source);
        long remaining = Math.max(0, source.getDailyLimitMinor() - spentToday);
        if (amount.minorUnits() > remaining) {
            Money remainingMoney = Money.ofMinor(remaining, source.getCurrency());
            throw new ApiException(
                    ErrorCode.DAILY_LIMIT_EXCEEDED,
                    "This exceeds the account's daily limit. You can still send %s today.".formatted(remainingMoney),
                    Map.of("remaining", remainingMoney.toPlainString(), "currency", source.getCurrency()));
        }
    }

    /** Money already sent from the account today (in the bank's time zone). */
    public long spentToday(Account source) {
        Instant startOfDay =
                LocalDate.now(clock.withZone(bankZone)).atStartOfDay(bankZone).toInstant();
        return transactions.sumOutgoingSince(source.getId(), startOfDay);
    }

    /** Runs all fraud rules. Returns the reasons joined together if any rule flagged the transaction. */
    public Optional<String> screen(Account source, Money amount, TransactionType type) {
        FraudCheck check = new FraudCheck(source, amount, type, clock.instant());
        String reasons = rules.stream()
                .map(rule -> rule.evaluate(check))
                .flatMap(Optional::stream)
                .collect(Collectors.joining("; "));
        return reasons.isEmpty() ? Optional.empty() : Optional.of(reasons);
    }
}
