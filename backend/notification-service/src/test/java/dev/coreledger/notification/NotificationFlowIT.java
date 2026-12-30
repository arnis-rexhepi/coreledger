package dev.coreledger.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.coreledger.events.EventHeaders;
import dev.coreledger.events.Topics;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.redpanda.RedpandaContainer;

/** The consumer turns events into notifications and ignores redelivered duplicates. */
@SpringBootTest
@Import(NotificationFlowIT.Containers.class)
class NotificationFlowIT {

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    NotificationStore store;

    @Autowired
    LedgerEventHandler handler;

    @Test
    void theSameEventDeliveredTwiceNotifiesOnce() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String payload = """
                {"accountId":"%s","accountNumber":"CL00","customerId":"%s","accountName":"Main account",
                 "currency":"EUR","openedAt":"2026-12-01T10:00:00Z"}""".formatted(UUID.randomUUID(), customerId);

        send(eventId, "AccountOpened", payload);
        send(eventId, "AccountOpened", payload);

        await().atMost(Duration.ofSeconds(20))
                .until(() -> !store.forCustomer(customerId).isEmpty());
        // Give the duplicate time to arrive, then make sure it didn't add anything.
        Thread.sleep(1500);
        assertThat(store.forCustomer(customerId))
                .singleElement()
                .satisfies(n -> assertThat(n.subject()).isEqualTo("Your new account is ready"));
    }

    @Test
    void unknownEventTypesAreSkippedInsteadOfBlockingTheTopic() {
        assertThat(handler.handle(UUID.randomUUID(), "SomethingFromTheFuture", "{}"))
                .isFalse();
    }

    @Test
    void aTransferNotifiesSenderAndReceiver() {
        UUID sender = UUID.randomUUID();
        UUID receiver = UUID.randomUUID();
        String payload = """
                {"transactionId":"%s","transactionType":"TRANSFER","amount":"42.00","currency":"EUR",
                 "source":{"accountId":"%s","accountNumber":"CL11","customerId":"%s"},
                 "destination":{"accountId":"%s","accountNumber":"CL22","customerId":"%s"},
                 "description":"Dinner","completedAt":"2026-12-01T10:00:00Z"}""".formatted(UUID.randomUUID(), UUID.randomUUID(), sender, UUID.randomUUID(), receiver);

        assertThat(handler.handle(UUID.randomUUID(), "TransactionCompleted", payload))
                .isTrue();

        assertThat(store.forCustomer(sender))
                .singleElement()
                .satisfies(n -> assertThat(n.subject()).isEqualTo("Money sent"));
        assertThat(store.forCustomer(receiver))
                .singleElement()
                .satisfies(n -> assertThat(n.subject()).isEqualTo("Money received"));
    }

    private void send(UUID eventId, String type, String payload) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(Topics.ACCOUNTS, eventId.toString(), payload);
        record.headers().add(EventHeaders.EVENT_ID, eventId.toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add(EventHeaders.EVENT_TYPE, type.getBytes(StandardCharsets.UTF_8));
        kafka.send(record).get();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18-alpine");
        }

        @Bean
        @ServiceConnection
        RedpandaContainer redpanda() {
            return new QuietRedpandaContainer();
        }
    }
}
