package dev.coreledger.ledger.common.money;

import io.swagger.v3.oas.annotations.media.Schema;

/** Money as sent over the API: a decimal string plus a currency code, so clients never use floats. */
@Schema(description = "An exact amount of money")
public record MoneyDto(
        @Schema(example = "125.50", description = "Decimal amount as a string")
        String amount,

        @Schema(example = "EUR") String currency) {

    public static MoneyDto of(Money money) {
        return new MoneyDto(money.toPlainString(), money.currencyCode());
    }

    public static MoneyDto ofMinor(long minorUnits, String currency) {
        return of(Money.ofMinor(minorUnits, currency));
    }
}
