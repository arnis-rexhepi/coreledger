package dev.coreledger.events;

/** Header names for events, following the CloudEvents naming style. */
public final class EventHeaders {

    /** Unique event id. Consumers store it to skip duplicates. */
    public static final String EVENT_ID = "ce_id";

    /** Event type, see {@link EventType#wireName()}. */
    public static final String EVENT_TYPE = "ce_type";

    /** When the event happened, ISO-8601. */
    public static final String OCCURRED_AT = "ce_time";

    // The same three for events sent over HTTP. HTTP uses dashes because some proxies drop
    // headers with underscores.

    public static final String HTTP_EVENT_ID = "ce-id";

    public static final String HTTP_EVENT_TYPE = "ce-type";

    public static final String HTTP_OCCURRED_AT = "ce-time";

    /** Carries the secret the ledger and the notification service share, so nobody else can post events. */
    public static final String HTTP_SECRET = "X-Events-Secret";

    private EventHeaders() {}
}
