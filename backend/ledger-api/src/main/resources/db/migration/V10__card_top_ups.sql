-- Card payments made through Stripe's hosted payment page. A row is written before the customer is
-- sent to Stripe, and the money is only added once Stripe confirms the payment. Each Stripe session
-- can complete one top-up, and each top-up adds money exactly once.
create table card_top_ups (
    id                uuid primary key,
    customer_id       uuid        not null references users (id),
    account_id        uuid        not null references accounts (id),
    amount_minor      bigint      not null check (amount_minor > 0),
    currency          char(3)     not null references currencies (code),
    stripe_session_id text        unique,
    status            text        not null check (status in ('PENDING', 'COMPLETED', 'FAILED')),
    transaction_id    uuid        unique references transactions (id),
    failure_reason    text,
    created_at        timestamptz not null,
    completed_at      timestamptz,
    constraint card_top_ups_completed_chk check (status <> 'COMPLETED' or transaction_id is not null)
);

create index card_top_ups_customer_idx on card_top_ups (customer_id, created_at desc);
