package dev.coreledger.ledger.outbox;

import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Background job that moves events from the outbox table to Kafka.
 *
 * <p>Delivery is "at least once": if the app crashes after Kafka accepted an event but before we
 * marked it as published, it is sent again on restart. Consumers handle that by remembering
 * event ids they have already processed.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;
    private final EventPublisher publisher;
    private final TransactionTemplate transactionTemplate;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public OutboxRelay(
            OutboxRepository repository,
            EventPublisher publisher,
            TransactionTemplate transactionTemplate,
            CoreLedgerProperties properties,
            Clock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.transactionTemplate = transactionTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${coreledger.outbox.poll-interval:500ms}")
    public void scheduledRelay() {
        relayPending();
    }

    /** Publishes everything that is waiting, batch by batch. Returns how many events were sent. */
    public int relayPending() {
        int total = 0;
        int batchSize = properties.outbox().batchSize();
        while (true) {
            BatchResult result = transactionTemplate.execute(_ -> publishBatch(batchSize));
            if (result == null) {
                return total;
            }
            total += result.sent();
            // A short batch means the outbox is empty; a failure means "try again on the next tick".
            if (result.failed() || result.sent() < batchSize) {
                return total;
            }
        }
    }

    private BatchResult publishBatch(int batchSize) {
        List<OutboxEvent> batch = repository.lockNextBatch(batchSize);
        int sent = 0;
        for (OutboxEvent event : batch) {
            try {
                publisher.publish(event);
                event.markPublished(clock.instant());
                sent++;
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                event.markFailed(e.getMessage());
                log.warn("Could not publish event {} ({}), will retry", event.getId(), event.getEventType(), e);
                // Stop here so later events for the same account can't overtake this one.
                return new BatchResult(sent, true);
            }
        }
        return new BatchResult(sent, false);
    }

    private record BatchResult(int sent, boolean failed) {}
}
