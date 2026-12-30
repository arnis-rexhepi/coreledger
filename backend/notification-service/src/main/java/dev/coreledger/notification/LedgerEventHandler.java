package dev.coreledger.notification;

import dev.coreledger.events.EventType;
import dev.coreledger.events.LedgerEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Handles one event exactly once. The "already processed?" check and the new notifications are
 * saved in one database transaction, so a crash in the middle leaves neither behind and the
 * redelivered event is handled cleanly.
 */
@Service
public class LedgerEventHandler {

    private static final Logger log = LoggerFactory.getLogger(LedgerEventHandler.class);

    private final NotificationStore store;
    private final NotificationComposer composer;
    private final NotificationSender sender;
    private final TransactionTemplate transactionTemplate;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public LedgerEventHandler(
            NotificationStore store,
            NotificationComposer composer,
            NotificationSender sender,
            TransactionTemplate transactionTemplate,
            JsonMapper jsonMapper,
            Clock clock) {
        this.store = store;
        this.composer = composer;
        this.sender = sender;
        this.transactionTemplate = transactionTemplate;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /** Returns true if the event was new and handled, false if it was a duplicate or an unknown type. */
    public boolean handle(UUID eventId, String eventTypeName, String payload) {
        EventType type;
        try {
            type = EventType.fromWireName(eventTypeName);
        } catch (IllegalArgumentException e) {
            // A newer producer may send types we don't know yet; skipping them keeps us running.
            log.warn("Skipping unknown event type {} ({})", eventTypeName, eventId);
            return false;
        }
        LedgerEvent event = jsonMapper.readValue(payload, type.payloadType());
        Boolean handled = transactionTemplate.execute(_ -> {
            Instant now = clock.instant();
            if (!store.markProcessed(eventId, type.wireName(), now)) {
                log.debug("Duplicate event {} ignored", eventId);
                return false;
            }
            List<Notification> notifications = composer.compose(event);
            notifications.forEach(notification -> store.save(eventId, notification, now));
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    notifications.forEach(sender::send);
                }
            });
            return true;
        });
        return Boolean.TRUE.equals(handled);
    }
}
