package dev.coreledger.notification;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Stores processed event ids and the notifications that were sent. */
@Repository
public class NotificationStore {

    private final JdbcClient jdbc;

    public NotificationStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Remembers an event id. Returns false if it was already processed, which happens when Kafka
     * delivers the same event again (the producer side guarantees "at least once", not "exactly once").
     */
    public boolean markProcessed(UUID eventId, String eventType, Instant now) {
        return jdbc.sql("""
                        insert into processed_events (event_id, event_type, processed_at)
                        values (:id, :type, :now) on conflict do nothing
                        """)
                        .param("id", eventId)
                        .param("type", eventType)
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
    }

    public void save(UUID eventId, Notification notification, Instant now) {
        jdbc.sql("""
                        insert into notifications (id, event_id, customer_id, channel, subject, body, created_at)
                        values (:id, :eventId, :customerId, 'EMAIL', :subject, :body, :now)
                        """)
                .param("id", UUID.randomUUID())
                .param("eventId", eventId)
                .param("customerId", notification.customerId())
                .param("subject", notification.subject())
                .param("body", notification.body())
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<Notification> forCustomer(UUID customerId) {
        return jdbc.sql(
                        "select customer_id, subject, body from notifications where customer_id = :id order by created_at")
                .param("id", customerId)
                .query((rs, _) -> new Notification(
                        rs.getObject("customer_id", UUID.class), rs.getString("subject"), rs.getString("body")))
                .list();
    }

    /** One message in a customer's inbox. */
    public record InboxItem(UUID id, String subject, String body, Instant createdAt, boolean read) {}

    public List<InboxItem> inbox(UUID customerId, int limit) {
        return jdbc.sql("""
                        select id, subject, body, created_at, read_at from notifications
                        where customer_id = :id order by created_at desc, id desc limit :limit
                        """)
                .param("id", customerId)
                .param("limit", limit)
                .query((rs, _) -> new InboxItem(
                        rs.getObject("id", UUID.class),
                        rs.getString("subject"),
                        rs.getString("body"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("read_at") != null))
                .list();
    }

    public long unreadCount(UUID customerId) {
        return jdbc.sql("select count(*) from notifications where customer_id = :id and read_at is null")
                .param("id", customerId)
                .query(Long.class)
                .single();
    }

    // The customer id in the condition makes sure nobody can mark someone else's message.
    public void markRead(UUID customerId, UUID notificationId, Instant now) {
        jdbc.sql("""
                        update notifications set read_at = :now
                        where id = :id and customer_id = :customer and read_at is null
                        """)
                .param("now", Timestamp.from(now))
                .param("id", notificationId)
                .param("customer", customerId)
                .update();
    }

    public void markAllRead(UUID customerId, Instant now) {
        jdbc.sql("update notifications set read_at = :now where customer_id = :customer and read_at is null")
                .param("now", Timestamp.from(now))
                .param("customer", customerId)
                .update();
    }

    /** Keeps an unreadable event for inspection. Saving the same event twice changes nothing. */
    public void deadLetter(UUID eventId, String eventType, String payload, String error) {
        jdbc.sql("""
                        insert into dead_letter_events (event_id, event_type, payload, error, received_at)
                        values (:id, :type, :payload, :error, now()) on conflict do nothing
                        """)
                .param("id", eventId)
                .param("type", eventType)
                .param("payload", payload)
                .param("error", error == null ? "unknown error" : error)
                .update();
    }
}
