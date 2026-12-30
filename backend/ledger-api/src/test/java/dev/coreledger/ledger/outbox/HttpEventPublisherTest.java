package dev.coreledger.ledger.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.web.client.RestClient;

/** Events sent over HTTP carry their id, type and the shared secret, and failures are reported. */
class HttpEventPublisherTest {

    private HttpServer server;
    private final Map<String, String> received = new ConcurrentHashMap<>();
    private final AtomicInteger answer = new AtomicInteger(202);

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/events", exchange -> {
            received.put("secret", exchange.getRequestHeaders().getFirst("X-Events-Secret"));
            received.put("id", exchange.getRequestHeaders().getFirst("ce-id"));
            received.put("type", exchange.getRequestHeaders().getFirst("ce-type"));
            received.put("body", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(answer.get(), -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void postsTheEventWithItsHeaders() {
        OutboxEvent event = event();
        publisher().publish(event);

        assertThat(received)
                .containsEntry("secret", "s3cret")
                .containsEntry("id", event.getId().toString())
                .containsEntry("type", "AccountOpened")
                .containsEntry("body", "{\"hello\":\"world\"}");
    }

    @Test
    void anErrorAnswerFailsSoTheRelayTriesAgain() {
        answer.set(503);
        assertThatThrownBy(() -> publisher().publish(event())).isInstanceOf(Exception.class);
    }

    private HttpEventPublisher publisher() {
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/internal/events";
        CoreLedgerProperties properties = new Binder(new MapConfigurationPropertySource(Map.of(
                        "coreledger.events.transport", "HTTP",
                        "coreledger.events.http-url", url,
                        "coreledger.events.http-secret", "s3cret")))
                .bindOrCreate("coreledger", CoreLedgerProperties.class);
        return new HttpEventPublisher(properties, RestClient.builder());
    }

    private static OutboxEvent event() {
        return new OutboxEvent(
                "ACCOUNT", "acc-1", "AccountOpened", "coreledger.accounts", "{\"hello\":\"world\"}", Instant.now());
    }
}
