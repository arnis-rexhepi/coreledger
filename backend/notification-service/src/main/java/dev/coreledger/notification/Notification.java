package dev.coreledger.notification;

import java.util.UUID;

/** A message for one customer, produced from one event. */
public record Notification(UUID customerId, String subject, String body) {}
