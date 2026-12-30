-- Transfers set up to run later, once or on a repeating schedule.
create table scheduled_transfers (
    id                     uuid primary key,
    customer_id            uuid        not null references users (id),
    source_account_id      uuid        not null references accounts (id),
    destination_account_id uuid        not null references accounts (id),
    amount_minor           bigint      not null check (amount_minor > 0),
    currency               char(3)     not null references currencies (code),
    description            text,
    frequency              text        not null check (frequency in ('ONCE', 'DAILY', 'WEEKLY', 'MONTHLY')),
    -- Every run date is computed from start_date, so monthly transfers on the 31st don't drift to the 28th.
    start_date             date        not null,
    end_date               date,
    next_run_date          date,
    runs_completed         int         not null default 0,
    status                 text        not null check (status in ('ACTIVE', 'COMPLETED', 'CANCELLED')),
    last_run_at            timestamptz,
    last_transaction_id    uuid        references transactions (id),
    last_failure_reason    text,
    created_at             timestamptz not null,
    updated_at             timestamptz not null,
    constraint scheduled_transfers_dates_chk check (end_date is null or end_date >= start_date)
);

create index scheduled_transfers_due_idx on scheduled_transfers (next_run_date) where status = 'ACTIVE';
create index scheduled_transfers_customer_idx on scheduled_transfers (customer_id);
