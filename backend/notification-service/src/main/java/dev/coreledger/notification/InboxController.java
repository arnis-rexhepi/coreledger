package dev.coreledger.notification;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A customer's notification inbox. Customers only ever see their own messages. */
@RestController
@RequestMapping("/api/v1/notifications")
public class InboxController {

    private static final int MAX_PAGE = 50;

    private final NotificationStore store;
    private final Clock clock;

    public InboxController(NotificationStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /** The newest notifications and how many are unread. */
    @GetMapping
    public Inbox list(@AuthenticationPrincipal Jwt token, @RequestParam(defaultValue = "20") int limit) {
        UUID customer = UUID.fromString(token.getSubject());
        int size = Math.clamp(limit, 1, MAX_PAGE);
        return new Inbox(store.inbox(customer, size), store.unreadCount(customer));
    }

    /** Marks one notification as read. Unknown ids and other people's notifications are ignored. */
    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        store.markRead(UUID.fromString(token.getSubject()), id, clock.instant());
    }

    /** Marks every notification as read. */
    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@AuthenticationPrincipal Jwt token) {
        store.markAllRead(UUID.fromString(token.getSubject()), clock.instant());
    }

    /** One page of the inbox. */
    public record Inbox(List<NotificationStore.InboxItem> items, long unreadCount) {}
}
