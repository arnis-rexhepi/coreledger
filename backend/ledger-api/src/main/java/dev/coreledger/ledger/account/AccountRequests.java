package dev.coreledger.ledger.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request bodies for account endpoints. */
public final class AccountRequests {

    private AccountRequests() {}

    /** Open a new account. */
    public record Open(
            @NotBlank @Size(max = 60) String name,

            @NotBlank @Pattern(regexp = "[A-Za-z]{3}", message = "must be a 3-letter currency code")
            String currency) {}

    /** Freeze, unfreeze or close an account, with a reason for the audit log. */
    public record StatusChange(@NotBlank @Size(max = 300) String reason) {}

    /** Set a new daily outgoing limit, as a decimal amount in the account's currency. */
    public record DailyLimit(@NotBlank @Size(max = 20) String amount) {}
}
