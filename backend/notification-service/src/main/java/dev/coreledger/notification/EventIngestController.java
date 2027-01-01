package dev.coreledger.notification;

import dev.coreledger.events.EventHeaders;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;

/**
 * Receives ledger events over HTTP, for hosting without Kafka. Only the ledger API knows the
 * shared secret. Any 2xx answer tells the ledger the event is done, so events we can't read are
 * set aside (dead-lettered) and acknowledged, and they don't block the events behind them.
 */
@RestController
public class EventIngestController {

    private static final Logger log = LoggerFactory.getLogger(EventIngestController.class);

    private final LedgerEventHandler handler;
    private final NotificationStore store;
    private final byte[] secret;

    public EventIngestController(
            LedgerEventHandler handler,
            NotificationStore store,
            @Value("${coreledger.events-http-secret:}") String secret) {
        this.handler = handler;
        this.store = store;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    /** Handles one event. Duplicates are recognised by their id and ignored. */
    @PostMapping("/internal/events")
    public ResponseEntity<Void> receive(
            @RequestHeader(name = EventHeaders.HTTP_SECRET, required = false) String sentSecret,
            @RequestHeader(EventHeaders.HTTP_EVENT_ID) UUID eventId,
            @RequestHeader(EventHeaders.HTTP_EVENT_TYPE) String eventType,
            @RequestBody String payload) {
        if (secret.length == 0) {
            return ResponseEntity.notFound().build();
        }
        if (sentSecret == null || !MessageDigest.isEqual(secret, sentSecret.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            handler.handle(eventId, eventType, payload);
        } catch (IllegalArgumentException | JacksonException e) {
            log.error("Event {} ({}) could not be read and was set aside", eventId, eventType, e);
            store.deadLetter(eventId, eventType, payload, e.getMessage());
        }
        return ResponseEntity.accepted().build();
    }
}
