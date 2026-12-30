-- Saved contacts. Each customer keeps their own list, and the nickname is only shown to them.
create table payees (
    id          uuid primary key,
    customer_id uuid        not null references users (id),
    account_id  uuid        not null references accounts (id),
    nickname    text        not null check (length(nickname) between 1 and 60),
    created_at  timestamptz not null,
    constraint payees_one_per_account unique (customer_id, account_id)
);

-- "Pay me" links. The code in the link is random and long, so links can't be guessed.
create table payment_requests (
    id             uuid primary key,
    code           text        not null unique,
    requester_id   uuid        not null references users (id),
    account_id     uuid        not null references accounts (id),
    amount_minor   bigint      not null check (amount_minor > 0),
    currency       char(3)     not null references currencies (code),
    note           text,
    status         text        not null check (status in ('OPEN', 'PAID', 'CANCELLED')),
    paid_by        uuid        references users (id),
    transaction_id uuid        references transactions (id),
    created_at     timestamptz not null,
    expires_at     timestamptz not null,
    closed_at      timestamptz,
    -- A paid request always points at the payment that settled it.
    constraint payment_requests_paid_chk check (status <> 'PAID' or transaction_id is not null)
);

create index payment_requests_requester_idx on payment_requests (requester_id, created_at desc);
