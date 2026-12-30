package dev.coreledger.ledger.exchange;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Converts money between currencies using the stored exchange rates. */
@Service
public class ExchangeRateService {

    private final JdbcClient jdbcClient;

    public ExchangeRateService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Works out what {@code amount} is worth in {@code target}. The rate is applied with exact
     * decimal math and the result is rounded once, to the target's minor unit, using banker's
     * rounding (half-even) so rounding errors don't lean one way over many exchanges.
     */
    public Quote quote(Money amount, Currency target) {
        if (amount.currency().equals(target)) {
            throw new ApiException(ErrorCode.CURRENCY_MISMATCH, "Pick two different currencies to exchange");
        }
        BigDecimal rate = jdbcClient
                .sql("select rate from exchange_rates where base_currency = :base and quote_currency = :quote")
                .param("base", amount.currencyCode())
                .param("quote", target.getCurrencyCode())
                .query(BigDecimal.class)
                .optional()
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RATE_UNAVAILABLE,
                        "No exchange rate from %s to %s".formatted(amount.currencyCode(), target.getCurrencyCode())));
        Money converted = Money.fromDecimal(amount.toDecimal().multiply(rate), target, RoundingMode.HALF_EVEN);
        if (!converted.isPositive()) {
            throw new ApiException(ErrorCode.INVALID_AMOUNT, "Amount is too small to exchange");
        }
        return new Quote(amount, converted, rate.stripTrailingZeros());
    }

    /** All stored rates, for display. */
    public List<Rate> allRates() {
        return jdbcClient
                .sql("select base_currency, quote_currency, rate, updated_at from exchange_rates order by 1, 2")
                .query((rs, _) -> new Rate(
                        rs.getString("base_currency"),
                        rs.getString("quote_currency"),
                        rs.getBigDecimal("rate").stripTrailingZeros(),
                        rs.getTimestamp("updated_at").toInstant()))
                .list();
    }

    /** The result of a conversion: what you pay, what you get and the rate used. */
    public record Quote(Money source, Money target, BigDecimal rate) {}

    /** One stored rate: 1 base = rate quote. */
    public record Rate(String base, String quote, BigDecimal rate, Instant updatedAt) {}
}
