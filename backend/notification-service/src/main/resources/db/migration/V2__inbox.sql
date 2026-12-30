-- Customers read their notifications in the app; this marks which ones they have seen.
alter table notifications add column read_at timestamptz;

create index notifications_unread_idx on notifications (customer_id) where read_at is null;

-- Events that arrived over HTTP but could not be read. Kept for inspection, like the Kafka
-- dead-letter topic, so one bad event can't block the ones behind it.
create table dead_letter_events (
    event_id    uuid        primary key,
    event_type  text        not null,
    payload     text        not null,
    error       text        not null,
    received_at timestamptz not null
);
