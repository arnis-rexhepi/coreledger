-- Who did what and when. Written in the same database transaction as the action itself,
-- so there is never an action without its audit entry (or the other way round).
create sequence audit_log_id_seq;

create table audit_log (
    id          bigint primary key default nextval('audit_log_id_seq'),
    occurred_at timestamptz not null,
    actor_id    uuid        references users (id),
    actor_email text,
    actor_role  text        not null check (actor_role in ('CUSTOMER', 'ADMIN', 'SYSTEM', 'ANONYMOUS')),
    action      text        not null,
    target_type text,
    target_id   text,
    details     jsonb       not null default '{}'::jsonb,
    ip_address  text
);

alter sequence audit_log_id_seq owned by audit_log.id;

create index audit_log_occurred_idx on audit_log (occurred_at desc);
create index audit_log_actor_idx on audit_log (actor_id, occurred_at desc);
create index audit_log_target_idx on audit_log (target_type, target_id);
create index audit_log_action_idx on audit_log (action);

create function audit_reject_change() returns trigger
    language plpgsql as
$$
begin
    raise exception 'audit_log is append-only; % is not allowed', tg_op
        using errcode = 'insufficient_privilege';
end;
$$;

create trigger audit_log_append_only
    before update or delete on audit_log
    for each row execute function audit_reject_change();

-- Transactional outbox: events are saved here together with the change that caused them,
-- then a background relay sends them to Kafka. If the change rolls back, so does the event.
create table outbox_events (
    id             uuid primary key,
    aggregate_type text        not null,
    aggregate_id   text        not null,
    event_type     text        not null,
    topic          text        not null,
    payload        jsonb       not null,
    created_at     timestamptz not null,
    published_at   timestamptz,
    attempts       int         not null default 0,
    last_error     text
);

-- The relay only ever looks for unpublished events, so index just those.
create index outbox_unpublished_idx on outbox_events (created_at, id) where published_at is null;
create index outbox_created_idx on outbox_events (created_at desc);
