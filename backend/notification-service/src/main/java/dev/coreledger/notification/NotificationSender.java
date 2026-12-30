package dev.coreledger.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Delivers a notification. This demo writes to the log; a real bank would call an email or push
 * provider here. It runs after the database commit so a rollback never sends a message.
 */
@Component
public class NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(NotificationSender.class);

    public void send(Notification notification) {
        log.info("Notify customer {}: {} - {}", notification.customerId(), notification.subject(), notification.body());
    }
}
