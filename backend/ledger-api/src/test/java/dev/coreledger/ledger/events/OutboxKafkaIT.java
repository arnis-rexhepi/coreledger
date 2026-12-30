package dev.coreledger.ledger.events;

import static org.assertj.core.api.Assertions.assertThat;

import dev.coreledger.events.EventHeaders;
import dev.coreledger.events.Topics;
import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.outbox.OutboxRelay;
import dev.coreledger.ledger.outbox.OutboxRepository;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.QuietRedpandaContainer;
import dev.coreledger.ledger.support.TestcontainersConfig;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.redpanda.RedpandaContainer;

/** Events written to the outbox reach a real Kafka-compatible broker (Redpanda) with the right headers. */
@SpringBootTest(properties = "coreledger.events.transport=KAFKA")
@ActiveProfiles("test")
@Import({TestcontainersConfig.class, OutboxKafkaIT.Broker.class, Fixtures.class})
class OutboxKafkaIT {

    @Autowired
    Fixtures fixtures;

    @Autowired
    OutboxRelay relay;

    @Autowired
    OutboxRepository outbox;

    @Autowired
    RedpandaContainer redpanda;

    @Test
    void relayPublishesPendingEventsWithIdAndTypeHeaders() {
        AuthenticatedUser ana = fixtures.customer("Ana");
        AuthenticatedUser ben = fixtures.customer("Ben");
        AccountDto from = fixtures.fundedAccount(ana, "EUR", "100.00");
        AccountDto to = fixtures.account(ben, "EUR");
        LedgerTransaction transfer = fixtures.transfer(ana, from, to, "12.00");

        assertThat(relay.relayPending()).isGreaterThanOrEqualTo(4);
        assertThat(outbox.countByPublishedAtIsNull()).isZero();

        List<ConsumerRecord<String, String>> records = readAll(Topics.TRANSACTIONS);
        ConsumerRecord<String, String> completed = records.stream()
                .filter(record -> record.key().equals(transfer.getId().toString()))
                .findFirst()
                .orElseThrow();
        assertThat(header(completed, EventHeaders.EVENT_TYPE)).isEqualTo("TransactionCompleted");
        assertThat(UUID.fromString(header(completed, EventHeaders.EVENT_ID))).isNotNull();
        assertThat(completed.value())
                .contains("12.00")
                .contains(to.accountNumber())
                .contains("TRANSFER");
    }

    private List<ConsumerRecord<String, String>> readAll(String topic) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                redpanda.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class);
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
            consumer.subscribe(List.of(topic));
            long deadline = System.currentTimeMillis() + 15_000;
            while (System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
                if (!records.isEmpty() && consumer.poll(Duration.ofMillis(500)).isEmpty()) {
                    break;
                }
            }
        }
        return records;
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        return new String(record.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Broker {

        @Bean
        @ServiceConnection
        RedpandaContainer redpanda() {
            return new QuietRedpandaContainer();
        }
    }
}
