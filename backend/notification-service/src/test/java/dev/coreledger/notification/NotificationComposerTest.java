package dev.coreledger.notification;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.events.TransactionCompleted;
import dev.coreledger.events.TransactionCompleted.Party;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationComposerTest {

    private final NotificationComposer composer = new NotificationComposer();
    private final UUID ana = UUID.randomUUID();
    private final UUID ben = UUID.randomUUID();
    private final Party anaEur = new Party(UUID.randomUUID(), "CL11", ana);
    private final Party anaUsd = new Party(UUID.randomUUID(), "CL12", ana);
    private final Party benEur = new Party(UUID.randomUUID(), "CL21", ben);

    @Test
    void anExchangeSaysWhatLeftAndWhatArrived() {
        var event = completed("EXCHANGE", anaEur, anaUsd, "108.42", "USD");

        assertThat(composer.compose(event)).singleElement().satisfies(n -> {
            assertThat(n.customerId()).isEqualTo(ana);
            assertThat(n.subject()).isEqualTo("Currency exchanged");
            assertThat(n.body()).isEqualTo("100.00 EUR from account CL11 became 108.42 USD in account CL12.");
        });
    }

    @Test
    void anOlderExchangeEventWithoutTheReceivedAmountStillReadsWell() {
        var event = completed("EXCHANGE", anaEur, anaUsd, null, null);

        assertThat(composer.compose(event))
                .singleElement()
                .satisfies(n -> assertThat(n.body())
                        .isEqualTo("100.00 EUR from account CL11 was exchanged into account CL12."));
    }

    @Test
    void moneyMovedBetweenOwnAccountsIsOneMessageNamingBoth() {
        var event = completed("TRANSFER", anaEur, new Party(UUID.randomUUID(), "CL13", ana), null, null);

        assertThat(composer.compose(event)).singleElement().satisfies(n -> {
            assertThat(n.subject()).isEqualTo("Money moved between your accounts");
            assertThat(n.body()).isEqualTo("100.00 EUR moved from account CL11 to account CL13.");
        });
    }

    @Test
    void aTransferToSomeoneElseNotifiesBothPeople() {
        var messages = composer.compose(completed("TRANSFER", anaEur, benEur, null, null));

        assertThat(messages).extracting(Notification::customerId).containsExactly(ana, ben);
        assertThat(messages).extracting(Notification::subject).containsExactly("Money sent", "Money received");
    }

    @Test
    void cashDepositsOnlyNotifyTheCustomer() {
        assertThat(composer.compose(completed("DEPOSIT", null, anaEur, null, null)))
                .singleElement()
                .satisfies(n -> assertThat(n.subject()).isEqualTo("Money received"));
    }

    @Test
    void aCardTopUpSaysItWasPaidByCard() {
        TransactionCompleted topUp = new TransactionCompleted(
                UUID.randomUUID(),
                "DEPOSIT",
                "25.00",
                "EUR",
                null,
                anaEur,
                "Card top-up",
                Instant.parse("2026-12-01T10:00:00Z"),
                null,
                null,
                "CARD");

        assertThat(composer.compose(topUp)).singleElement().satisfies(n -> {
            assertThat(n.subject()).isEqualTo("Card top-up");
            assertThat(n.body()).startsWith("25.00 EUR paid by card arrived in account");
        });
    }

    private static TransactionCompleted completed(
            String type, Party source, Party destination, String receivedAmount, String receivedCurrency) {
        return new TransactionCompleted(
                UUID.randomUUID(),
                type,
                "100.00",
                "EUR",
                source,
                destination,
                null,
                Instant.parse("2026-12-01T10:00:00Z"),
                receivedAmount,
                receivedCurrency,
                null);
    }
}
