package dev.coreledger.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.coreledger.events.EventHeaders;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Events posted over HTTP, and the inbox API customers read their notifications from. */
@SpringBootTest(properties = {"coreledger.events-http-secret=test-secret", "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
@Import(InboxApiIT.Database.class)
class InboxApiIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    NotificationStore store;

    @Test
    void eventsNeedTheSharedSecretAndDuplicatesAreIgnored() throws Exception {
        UUID customer = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();

        postEvent(eventId, accountOpened(customer), "wrong-secret").andExpect(status().isUnauthorized());
        assertThat(store.forCustomer(customer)).isEmpty();

        postEvent(eventId, accountOpened(customer), "test-secret").andExpect(status().isAccepted());
        postEvent(eventId, accountOpened(customer), "test-secret").andExpect(status().isAccepted());
        assertThat(store.forCustomer(customer)).hasSize(1);
    }

    @Test
    void unreadableEventsAreSetAsideInsteadOfBlockingTheOutbox() throws Exception {
        postEvent(UUID.randomUUID(), "{not json", "test-secret").andExpect(status().isAccepted());
    }

    @Test
    void customersReadAndMarkOnlyTheirOwnNotifications() throws Exception {
        UUID ana = UUID.randomUUID();
        UUID ben = UUID.randomUUID();
        postEvent(UUID.randomUUID(), accountOpened(ana), "test-secret").andExpect(status().isAccepted());
        postEvent(UUID.randomUUID(), accountOpened(ana), "test-secret").andExpect(status().isAccepted());

        mvc.perform(get("/api/v1/notifications").with(customer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].subject").value("Your new account is ready"))
                .andExpect(jsonPath("$.unreadCount").value(2));
        mvc.perform(get("/api/v1/notifications").with(customer(ben)))
                .andExpect(jsonPath("$.items.length()").value(0));

        // Ben can't mark Ana's message as read, even with its id.
        String first = store.inbox(ana, 1).getFirst().id().toString();
        mvc.perform(post("/api/v1/notifications/" + first + "/read").with(customer(ben)))
                .andExpect(status().isNoContent());
        assertThat(store.unreadCount(ana)).isEqualTo(2);

        mvc.perform(post("/api/v1/notifications/" + first + "/read").with(customer(ana)))
                .andExpect(status().isNoContent());
        assertThat(store.unreadCount(ana)).isEqualTo(1);
        mvc.perform(post("/api/v1/notifications/read-all").with(customer(ana))).andExpect(status().isNoContent());
        assertThat(store.unreadCount(ana)).isZero();
    }

    @Test
    void theInboxNeedsACustomerToken() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/notifications").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_OPERATOR"))))
                .andExpect(status().isForbidden());
    }

    private ResultActions postEvent(UUID eventId, String payload, String secret) throws Exception {
        return mvc.perform(post("/internal/events")
                .header(EventHeaders.HTTP_SECRET, secret)
                .header("ce-id", eventId.toString())
                .header("ce-type", "AccountOpened")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload));
    }

    private static RequestPostProcessor customer(UUID id) {
        return jwt().jwt(token -> token.subject(id.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private static String accountOpened(UUID customer) {
        return """
                {"accountId":"%s","accountNumber":"CL00","customerId":"%s","accountName":"Main account",
                 "currency":"EUR","openedAt":"2026-12-01T10:00:00Z"}""".formatted(UUID.randomUUID(), customer);
    }

    // No Kafka here: these events arrive over HTTP.
    @TestConfiguration(proxyBeanMethods = false)
    static class Database {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18-alpine");
        }
    }
}
