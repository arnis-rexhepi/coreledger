package dev.coreledger.ledger.common.money;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The currencies the bank supports, read from the {@code currencies} table. */
@Component
public class CurrencyCatalog {

    private final JdbcClient jdbcClient;
    private final AtomicReference<List<SupportedCurrency>> cache = new AtomicReference<>();

    public CurrencyCatalog(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** All supported currencies. The list rarely changes, so it is loaded once. */
    public List<SupportedCurrency> all() {
        List<SupportedCurrency> current = cache.get();
        if (current == null) {
            current = jdbcClient
                    .sql("select code, name, minor_units from currencies order by code")
                    .query((rs, _) ->
                            new SupportedCurrency(rs.getString("code"), rs.getString("name"), rs.getInt("minor_units")))
                    .list();
            cache.set(current);
        }
        return current;
    }

    /** Returns the currency if the bank supports it, otherwise a 400 error. */
    public Currency require(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        return all().stream()
                .filter(currency -> currency.code().equals(normalized))
                .findFirst()
                .map(currency -> Currency.getInstance(currency.code()))
                .orElseThrow(() ->
                        new ApiException(ErrorCode.UNSUPPORTED_CURRENCY, "Currency " + code + " is not supported"));
    }

    /** A supported currency and its number of decimals. */
    public record SupportedCurrency(String code, String name, int minorUnits) {}
}
