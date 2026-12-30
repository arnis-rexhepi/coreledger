package dev.coreledger.ledger.topup;

import dev.coreledger.ledger.common.money.MoneyDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Request and response bodies for card top-ups. */
public final class TopUpDtos {

    private TopUpDtos() {}

    /** Whether card top-ups are on, and the amounts allowed per payment in the account's currency. */
    public record TopUpOptions(boolean enabled, boolean testMode, String minAmount, String maxAmount) {}

    public record TopUpStartRequest(
            @NotNull UUID accountId,

            @NotBlank @Size(max = 20) @Schema(example = "50.00")
            String amount) {}

    /** The new top-up and the Stripe page to send the customer to. */
    public record TopUpStarted(UUID id, String checkoutUrl) {}

    public record TopUpConfirmRequest(
            @NotBlank @Size(max = 200) String sessionId) {}

    public record TopUpDto(
            UUID id,
            CardTopUpStatus status,
            MoneyDto amount,
            UUID accountId,
            String accountName,
            @Nullable UUID transactionId,
            Instant createdAt,
            @Nullable Instant completedAt) {}
}
