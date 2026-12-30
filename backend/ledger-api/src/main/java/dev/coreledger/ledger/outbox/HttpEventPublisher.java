package dev.coreledger.ledger.outbox;

import dev.coreledger.events.EventHeaders;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Posts outbox events straight to the notification service, for hosting without a Kafka broker.
 * The relay only marks an event as published after a 2xx answer, so delivery is still "at least
 * once", and the notification service ignores duplicates exactly as it does for Kafka.
 */
@Component
@ConditionalOnProperty(name = "coreledger.events.transport", havingValue = "HTTP")
public class HttpEventPublisher implements EventPublisher {

    /** Header carrying the secret shared with the notification service. */
    static final String SECRET_HEADER = "X-Events-Secret";

    private final RestClient client;
    private final String secret;

    public HttpEventPublisher(CoreLedgerProperties properties) {
        CoreLedgerProperties.Events events = properties.events();
        if (events.httpUrl().isBlank() || events.httpSecret().isBlank()) {
            throw new IllegalStateException("EVENTS_HTTP_URL and EVENTS_HTTP_SECRET are required for HTTP events");
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory();
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        // Built here rather than injected: Spring Boot only provides a RestClient.Builder when its
        // separate rest-client module is on the classpath, and this one client needs nothing from it.
        this.client = RestClient.builder()
                .baseUrl(events.httpUrl())
                .requestFactory(requestFactory)
                .build();
        this.secret = events.httpSecret();
    }

    @Override
    public void publish(OutboxEvent event) {
        // Throws for any non-2xx answer, which leaves the event in the outbox for the next attempt.
        client.post()
                .contentType(MediaType.APPLICATION_JSON)
                .header(SECRET_HEADER, secret)
                .header(EventHeaders.HTTP_EVENT_ID, event.getId().toString())
                .header(EventHeaders.HTTP_EVENT_TYPE, event.getEventType())
                .header(EventHeaders.HTTP_OCCURRED_AT, event.getCreatedAt().toString())
                .body(event.getPayload())
                .retrieve()
                .toBodilessEntity();
    }
}
