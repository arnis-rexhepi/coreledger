package dev.coreledger.ledger.outbox;

/** Sends one outbox event to the outside world. Must throw if the event was not delivered. */
public interface EventPublisher {

    void publish(OutboxEvent event) throws Exception;
}
