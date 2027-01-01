package dev.coreledger.ledger.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import dev.coreledger.events.EventHeaders;
import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.outbox.OutboxRelay;
import dev.coreledger.ledger.outbox.OutboxRepository;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.support.Fixtures;
import dev.coreledger.ledger.support.TestcontainersConfig;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The whole application starts with HTTP events (the setup for hosts without Kafka) and the relay
 * delivers each event, with its id and the shared secret, to the notification service's address.
 */
@SpringBootTest(properties = {"coreledger.events.transport=HTTP", "coreledger.events.http-secret=test-secret"})
@ActiveProfiles("test")
@Import({TestcontainersConfig.class, Fixtures.class})
class OutboxHttpIT {

    // Stands in for the notification service: records what arrives and answers 202.
    private static final List<String[]> received = new CopyOnWriteArrayList<>();
    private static final HttpServer notifications = startNotifications();

    @Autowired
    Fixtures fixtures;

    @Autowired
    OutboxRelay relay;

    @Autowired
    OutboxRepository outbox;

    @DynamicPropertySource
    static void notificationAddress(DynamicPropertyRegistry registry) {
        registry.add(
                "coreledger.events.http-url",
                () -> "http://127.0.0.1:" + notifications.getAddress().getPort() + "/internal/events");
    }

    @AfterAll
    static void stopNotifications() {
        notifications.stop(0);
    }

    @Test
    void relayPostsEveryPendingEventToTheNotificationService() {
        AuthenticatedUser ana = fixtures.customer("Ana Http");
        AccountDto account = fixtures.fundedAccount(ana, "EUR", "50.00");

        assertThat(relay.relayPending()).isPositive();
        assertThat(outbox.countByPublishedAtIsNull()).isZero();
        assertThat(received).isNotEmpty().allSatisfy(headers -> {
            assertThat(headers[0]).isEqualTo("test-secret");
            assertThat(headers[1]).isNotBlank();
        });
        assertThat(account.id()).isNotNull();
    }

    private static HttpServer startNotifications() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal/events", exchange -> {
                received.add(new String[] {
                    exchange.getRequestHeaders().getFirst(EventHeaders.HTTP_SECRET),
                    exchange.getRequestHeaders().getFirst(EventHeaders.HTTP_EVENT_ID)
                });
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(202, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
