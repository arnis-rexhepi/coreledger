package dev.coreledger.ledger.outbox;

import dev.coreledger.events.AccountOpened;
import dev.coreledger.events.AccountStatusChanged;
import dev.coreledger.events.EventType;
import dev.coreledger.events.LedgerEvent;
import dev.coreledger.events.ScheduledTransferFailed;
import dev.coreledger.events.TransactionCompleted;
import dev.coreledger.events.TransactionHeld;
import dev.coreledger.events.TransactionReviewed;
import java.time.Clock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Saves events into the outbox table as part of the current database transaction. */
@Component
public class OutboxWriter {

    private final OutboxRepository repository;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public OutboxWriter(OutboxRepository repository, JsonMapper jsonMapper, Clock clock) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /**
     * Adds an event to the outbox. MANDATORY makes this fail loudly if called outside a transaction,
     * because then the event could be saved without the change it describes.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(LedgerEvent event) {
        EventType type = EventType.of(event);
        repository.save(new OutboxEvent(
                aggregateType(event),
                event.aggregateId(),
                type.wireName(),
                type.topic(),
                jsonMapper.writeValueAsString(event),
                clock.instant()));
    }

    private static String aggregateType(LedgerEvent event) {
        return switch (event) {
            case AccountOpened _, AccountStatusChanged _ -> "Account";
            case TransactionCompleted _, TransactionHeld _, TransactionReviewed _ -> "Transaction";
            case ScheduledTransferFailed _ -> "ScheduledTransfer";
        };
    }
}
