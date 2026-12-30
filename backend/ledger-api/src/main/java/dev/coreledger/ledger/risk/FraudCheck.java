package dev.coreledger.ledger.risk;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.transaction.TransactionType;
import java.time.Instant;

/** Everything a fraud rule may look at for one outgoing transaction. */
public record FraudCheck(Account source, Money amount, TransactionType type, Instant now) {}
