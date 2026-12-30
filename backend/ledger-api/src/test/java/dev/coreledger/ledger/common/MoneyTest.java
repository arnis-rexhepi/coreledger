package dev.coreledger.ledger.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    @Test
    void parsesDecimalsIntoExactMinorUnits() {
        assertThat(Money.parsePositive("10.50", EUR).minorUnits()).isEqualTo(1050);
        assertThat(Money.parsePositive("0.1", EUR).minorUnits()).isEqualTo(10);
        assertThat(Money.parsePositive("7", EUR).minorUnits()).isEqualTo(700);
        assertThat(Money.parsePositive("12.300", EUR).minorUnits()).isEqualTo(1230);
    }

    @Test
    void addsWithoutFloatingPointErrors() {
        Money sum = Money.parsePositive("0.10", EUR).plus(Money.parsePositive("0.20", EUR));
        assertThat(sum.toPlainString()).isEqualTo("0.30");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-5.00", "1.005", "abc", "", "1e3", "1000000000.01"})
    void rejectsInvalidAmounts(String input) {
        assertThatThrownBy(() -> Money.parsePositive(input, EUR)).isInstanceOf(ApiException.class);
    }

    @Test
    void roundsHalfToEvenWhenConverting() {
        assertThat(Money.fromDecimal(new BigDecimal("1.125"), EUR, RoundingMode.HALF_EVEN)
                        .minorUnits())
                .isEqualTo(112);
        assertThat(Money.fromDecimal(new BigDecimal("1.135"), EUR, RoundingMode.HALF_EVEN)
                        .minorUnits())
                .isEqualTo(114);
    }

    @Test
    void refusesToMixCurrencies() {
        Money eur = Money.ofMinor(100, "EUR");
        Money usd = Money.ofMinor(100, "USD");
        assertThatThrownBy(() -> eur.plus(usd)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void detectsOverflowInsteadOfWrappingAround() {
        Money huge = Money.ofMinor(Long.MAX_VALUE, "EUR");
        assertThatThrownBy(() -> huge.plus(Money.ofMinor(1, "EUR"))).isInstanceOf(ArithmeticException.class);
    }
}
