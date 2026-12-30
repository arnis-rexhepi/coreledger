-- Event ids we have already handled, so a redelivered event is ignored.
create table processed_events (
    event_id     uuid primary key,
    event_type   text        not null,
    processed_at timestamptz not null
);

-- Messages sent to customers.
create table notifications (
    id          uuid primary key,
    event_id    uuid        not null references processed_events (event_id),
    customer_id uuid        not null,
    channel     text        not null,
    subject     text        not null,
    body        text        not null,
    created_at  timestamptz not null
);

create index notifications_customer_idx on notifications (customer_id, created_at desc);
