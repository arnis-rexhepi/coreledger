package dev.coreledger.ledger.outbox;

import dev.coreledger.events.EventHeaders;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Publishes outbox events to Kafka and waits for the broker to confirm. */
@Component
@ConditionalOnProperty(name = "coreledger.events.transport", havingValue = "KAFKA", matchIfMissing = true)
public class KafkaEventPublisher implements EventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;

    public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(OutboxEvent event) throws Exception {
        // The aggregate id is the key, so all events for one account or transaction go to the same
        // partition and are read in the order they happened.
        ProducerRecord<String, String> record = new ProducerRecord<>(
                event.getTopic(),
                null,
                event.getCreatedAt().toEpochMilli(),
                event.getAggregateId(),
                event.getPayload());
        record.headers().add(EventHeaders.EVENT_ID, bytes(event.getId().toString()));
        record.headers().add(EventHeaders.EVENT_TYPE, bytes(event.getEventType()));
        record.headers()
                .add(EventHeaders.OCCURRED_AT, bytes(event.getCreatedAt().toString()));
        // Wait for the acknowledgement: we only mark the event as published once Kafka has it.
        kafkaTemplate.send(record).get(10, TimeUnit.SECONDS);
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
