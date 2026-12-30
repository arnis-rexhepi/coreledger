package dev.coreledger.ledger.payee;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** Requests and responses for saved contacts. */
public final class PayeeDtos {

    private PayeeDtos() {}

    /**
     * A saved contact. The holder's surname is shortened, as in an account lookup, so saving
     * contacts can't be used to collect full names.
     */
    public record PayeeDto(
            UUID id,
            String nickname,
            String accountNumber,
            String holderName,
            String currency,
            boolean canReceive,
            Instant createdAt) {}

    /** Someone the customer has paid before but hasn't saved yet. */
    public record RecentRecipientDto(
            String accountNumber, String holderName, String currency, boolean canReceive, Instant lastPaidAt) {}

    public record CreatePayeeRequest(
            @NotBlank @Size(max = 40) String accountNumber,
            @NotBlank @Size(max = 60) String nickname) {}
}
