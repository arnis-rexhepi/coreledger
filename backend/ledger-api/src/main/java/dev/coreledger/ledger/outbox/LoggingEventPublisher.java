package dev.coreledger.ledger.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Used where no Kafka broker is available (the free live demo). Events still go through the
 * outbox and the relay exactly as in production; only the last hop is a log line.
 */
@Component
@ConditionalOnProperty(name = "coreledger.events.transport", havingValue = "LOG")
public class LoggingEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisher.class);

    @Override
    public void publish(OutboxEvent event) {
        log.info(
                "Event {} {} for {} {}: {}",
                event.getEventType(),
                event.getId(),
                event.getAggregateType(),
                event.getAggregateId(),
                event.getPayload());
    }
}
