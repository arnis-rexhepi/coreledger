package dev.coreledger.notification;

import dev.coreledger.events.EventHeaders;
import dev.coreledger.events.Topics;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka entry point. The offset is committed only after {@link LedgerEventHandler} returns successfully. */
@Component
public class LedgerEventListener {

    private final LedgerEventHandler handler;

    public LedgerEventListener(LedgerEventHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(
            topics = {Topics.ACCOUNTS, Topics.TRANSACTIONS},
            groupId = "${spring.kafka.consumer.group-id:notification-service}")
    public void onEvent(ConsumerRecord<String, String> record) {
        UUID eventId = UUID.fromString(header(record, EventHeaders.EVENT_ID));
        handler.handle(eventId, header(record, EventHeaders.EVENT_TYPE), record.value());
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        if (header == null) {
            throw new IllegalArgumentException("Missing header " + name);
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }
}
