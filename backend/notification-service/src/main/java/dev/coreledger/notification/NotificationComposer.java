package dev.coreledger.notification;

import dev.coreledger.events.AccountOpened;
import dev.coreledger.events.AccountStatusChanged;
import dev.coreledger.events.LedgerEvent;
import dev.coreledger.events.ScheduledTransferFailed;
import dev.coreledger.events.TransactionCompleted;
import dev.coreledger.events.TransactionHeld;
import dev.coreledger.events.TransactionReviewed;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Decides who hears about an event and what the message says. Because {@link LedgerEvent} is
 * sealed, the compiler makes sure every event type is handled here.
 */
@Component
public class NotificationComposer {

    public List<Notification> compose(LedgerEvent event) {
        return switch (event) {
            case AccountOpened opened ->
                List.of(new Notification(
                        opened.customerId(),
                        "Your new account is ready",
                        "Your %s account \"%s\" (%s) is open and ready to use."
                                .formatted(opened.currency(), opened.accountName(), opened.accountNumber())));
            case AccountStatusChanged changed ->
                List.of(new Notification(
                        changed.customerId(),
                        "Your account is now " + changed.newStatus().toLowerCase(),
                        "Account %s changed from %s to %s. Reason: %s"
                                .formatted(
                                        changed.accountNumber(),
                                        changed.previousStatus().toLowerCase(),
                                        changed.newStatus().toLowerCase(),
                                        changed.reason())));
            case TransactionCompleted completed -> completedMessages(completed);
            case TransactionHeld held ->
                List.of(new Notification(
                        held.customerId(),
                        "We're checking a payment",
                        "Your payment of %s %s is on hold while we run a routine check. We'll let you know once it's done."
                                .formatted(held.amount(), held.currency())));
            case TransactionReviewed reviewed ->
                List.of(new Notification(
                        reviewed.customerId(),
                        "APPROVED".equals(reviewed.decision())
                                ? "Your payment was released"
                                : "Your payment was returned",
                        "APPROVED".equals(reviewed.decision())
                                ? "Your payment of %s %s has been checked and sent."
                                        .formatted(reviewed.amount(), reviewed.currency())
                                : "Your payment of %s %s was not sent and the money is back in your account."
                                        .formatted(reviewed.amount(), reviewed.currency())));
            case ScheduledTransferFailed failed ->
                List.of(new Notification(
                        failed.customerId(),
                        "A scheduled transfer didn't go through",
                        "Your scheduled transfer of %s %s on %s could not be made: %s"
                                .formatted(failed.amount(), failed.currency(), failed.runDate(), failed.reason())));
        };
    }

    // Sender and receiver each get their own message; the bank's internal side gets none.
    // Money moved between one customer's own accounts gets a single message that names both.
    private static List<Notification> completedMessages(TransactionCompleted event) {
        String money = event.amount() + " " + event.currency();
        if (betweenOwnAccounts(event)) {
            return List.of(ownAccountsMessage(event, money));
        }
        List<Notification> messages = new ArrayList<>(2);
        if (event.source() != null && event.source().customerId() != null) {
            messages.add(new Notification(
                    event.source().customerId(),
                    "Money sent",
                    "%s left account %s.".formatted(money, event.source().accountNumber())));
        }
        if (event.destination() != null && event.destination().customerId() != null) {
            String account = event.destination().accountNumber();
            messages.add(
                    "CARD".equals(event.origin())
                            ? new Notification(
                                    event.destination().customerId(),
                                    "Card top-up",
                                    "%s paid by card arrived in account %s.".formatted(money, account))
                            : new Notification(
                                    event.destination().customerId(),
                                    "Money received",
                                    "%s arrived in account %s.".formatted(money, account)));
        }
        return messages;
    }

    private static boolean betweenOwnAccounts(TransactionCompleted event) {
        return event.source() != null
                && event.destination() != null
                && event.source().customerId() != null
                && event.source().customerId().equals(event.destination().customerId());
    }

    private static Notification ownAccountsMessage(TransactionCompleted event, String money) {
        String from = event.source().accountNumber();
        String to = event.destination().accountNumber();
        if ("EXCHANGE".equals(event.transactionType())) {
            // Older events carry no received amount, so fall back to naming only what was exchanged.
            String body = event.receivedAmount() == null
                    ? "%s from account %s was exchanged into account %s.".formatted(money, from, to)
                    : "%s from account %s became %s %s in account %s."
                            .formatted(money, from, event.receivedAmount(), event.receivedCurrency(), to);
            return new Notification(event.source().customerId(), "Currency exchanged", body);
        }
        return new Notification(
                event.source().customerId(),
                "Money moved between your accounts",
                "%s moved from account %s to account %s.".formatted(money, from, to));
    }
}
