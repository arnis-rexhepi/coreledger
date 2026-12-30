package dev.coreledger.ledger.common.money;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An exact amount of money, stored as whole minor units (cents for EUR) in a {@code long}.
 * Floating point numbers are never used for money because they can't represent 0.10 exactly.
 */
public record Money(long minorUnits, Currency currency) {

    /** The largest amount a single operation may move, far below the {@code long} limit. */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000");

    private static final Pattern PLAIN_DECIMAL = Pattern.compile("\\d{1,12}(\\.\\d{1,8})?");

    public Money {
        Objects.requireNonNull(currency, "currency");
    }

    /** Creates money from minor units and an ISO currency code, e.g. {@code ofMinor(1050, "EUR")} is 10.50 EUR. */
    public static Money ofMinor(long minorUnits, String currencyCode) {
        return new Money(minorUnits, Currency.getInstance(currencyCode));
    }

    /**
     * Parses a decimal amount like "10.50". Rejects anything that isn't a positive number with at most
     * as many decimals as the currency allows, so "10.505 EUR" is an error instead of being rounded silently.
     */
    public static Money parsePositive(String amount, Currency currency) {
        // Only plain decimals: BigDecimal would also accept "1e3" or "+5", which no person means to type.
        if (amount == null || !PLAIN_DECIMAL.matcher(amount.trim()).matches()) {
            throw new ApiException(ErrorCode.INVALID_AMOUNT, "Amount must be a number like 125.50");
        }
        BigDecimal value = new BigDecimal(amount.trim());
        int decimals = currency.getDefaultFractionDigits();
        if (value.signum() <= 0) {
            throw new ApiException(ErrorCode.INVALID_AMOUNT, "Amount must be greater than zero");
        }
        if (value.stripTrailingZeros().scale() > decimals) {
            throw new ApiException(
                    ErrorCode.INVALID_AMOUNT,
                    "%s amounts can have at most %d decimals".formatted(currency.getCurrencyCode(), decimals));
        }
        if (value.compareTo(MAX_AMOUNT) > 0) {
            throw new ApiException(ErrorCode.INVALID_AMOUNT, "Amount is above the maximum for one operation");
        }
        return new Money(value.movePointRight(decimals).longValueExact(), currency);
    }

    /** Converts a decimal value to money, rounding to the currency's minor unit with banker's rounding. */
    public static Money fromDecimal(BigDecimal value, Currency currency, RoundingMode rounding) {
        int decimals = currency.getDefaultFractionDigits();
        return new Money(
                value.setScale(decimals, rounding).movePointRight(decimals).longValueExact(), currency);
    }

    public String currencyCode() {
        return currency.getCurrencyCode();
    }

    /** The amount as an exact decimal, e.g. 1050 cents becomes 10.50. */
    public BigDecimal toDecimal() {
        return BigDecimal.valueOf(minorUnits, currency.getDefaultFractionDigits());
    }

    /** The amount as a plain string like "10.50", the format used in the API and events. */
    public String toPlainString() {
        return toDecimal().toPlainString();
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(minorUnits, other.minorUnits), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(minorUnits, other.minorUnits), currency);
    }

    public Money negate() {
        return new Money(Math.negateExact(minorUnits), currency);
    }

    public boolean isPositive() {
        return minorUnits > 0;
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Cannot combine " + currency + " with " + other.currency);
        }
    }

    @Override
    public String toString() {
        return toPlainString() + " " + currencyCode();
    }
}
