package dev.coreledger.events;

import java.util.Arrays;

/** Every event type with its topic and payload class, so producer and consumer agree on one list. */
public enum EventType {
    ACCOUNT_OPENED("AccountOpened", Topics.ACCOUNTS, AccountOpened.class),
    ACCOUNT_STATUS_CHANGED("AccountStatusChanged", Topics.ACCOUNTS, AccountStatusChanged.class),
    TRANSACTION_COMPLETED("TransactionCompleted", Topics.TRANSACTIONS, TransactionCompleted.class),
    TRANSACTION_HELD("TransactionHeld", Topics.TRANSACTIONS, TransactionHeld.class),
    TRANSACTION_REVIEWED("TransactionReviewed", Topics.TRANSACTIONS, TransactionReviewed.class),
    SCHEDULED_TRANSFER_FAILED("ScheduledTransferFailed", Topics.TRANSACTIONS, ScheduledTransferFailed.class);

    private final String wireName;
    private final String topic;
    private final Class<? extends LedgerEvent> payloadType;

    EventType(String wireName, String topic, Class<? extends LedgerEvent> payloadType) {
        this.wireName = wireName;
        this.topic = topic;
        this.payloadType = payloadType;
    }

    /** The name written to the message header, kept stable even if the enum is renamed. */
    public String wireName() {
        return wireName;
    }

    public String topic() {
        return topic;
    }

    public Class<? extends LedgerEvent> payloadType() {
        return payloadType;
    }

    /** Finds the type for a payload object. */
    public static EventType of(LedgerEvent event) {
        return Arrays.stream(values())
                .filter(type -> type.payloadType.isInstance(event))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown event " + event.getClass()));
    }

    /** Finds the type for a header value, or throws if a newer producer sent something unknown. */
    public static EventType fromWireName(String wireName) {
        return Arrays.stream(values())
                .filter(type -> type.wireName.equals(wireName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown event type " + wireName));
    }
}
