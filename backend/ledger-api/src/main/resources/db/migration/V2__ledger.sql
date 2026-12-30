-- One business operation (deposit, withdrawal, transfer, exchange) and its current state.
create table transactions (
    id                     uuid primary key,
    type                   text        not null check (type in ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'EXCHANGE')),
    status                 text        not null check (status in ('COMPLETED', 'PENDING_REVIEW', 'REJECTED')),
    amount_minor           bigint      not null check (amount_minor > 0),
    currency               char(3)     not null references currencies (code),
    source_account_id      uuid        references accounts (id),
    destination_account_id uuid        references accounts (id),
    -- For currency exchange: what the destination received, and the rate used.
    counter_amount_minor   bigint      check (counter_amount_minor > 0),
    counter_currency       char(3)     references currencies (code),
    exchange_rate          numeric(20, 10),
    description            text,
    initiated_by           uuid        references users (id),
    flag_reason            text,
    review_note            text,
    reviewed_by            uuid        references users (id),
    reviewed_at            timestamptz,
    created_at             timestamptz not null,
    completed_at           timestamptz
);

create index transactions_source_created_idx on transactions (source_account_id, created_at);
create index transactions_destination_created_idx on transactions (destination_account_id, created_at);
create index transactions_pending_idx on transactions (created_at) where status = 'PENDING_REVIEW';

-- The double-entry ledger. Each row moves money in or out of one account:
-- a positive amount adds to the account's balance (credit), a negative amount takes from it (debit).
-- For every transaction, the entries in each currency add up to exactly zero.
-- Ids come from a sequence one at a time while the account is locked, so per account they increase with time.
create sequence ledger_entries_id_seq;

create table ledger_entries (
    id                  bigint primary key default nextval('ledger_entries_id_seq'),
    transaction_id      uuid        not null references transactions (id),
    account_id          uuid        not null references accounts (id),
    amount_minor        bigint      not null check (amount_minor <> 0),
    currency            char(3)     not null references currencies (code),
    -- Account balance right after this entry. Makes statements cheap and helps reconciliation.
    balance_after_minor bigint      not null,
    created_at          timestamptz not null
);

alter sequence ledger_entries_id_seq owned by ledger_entries.id;

create index ledger_entries_account_idx on ledger_entries (account_id, id);
create index ledger_entries_transaction_idx on ledger_entries (transaction_id);

-- The books must balance. This check runs at COMMIT (deferred), after all entries of a
-- transaction are written, and rolls the whole database transaction back if a currency doesn't sum to zero.
create function ledger_check_balanced() returns trigger
    language plpgsql as
$$
declare
    unbalanced record;
begin
    select currency, sum(amount_minor) as total
    into unbalanced
    from ledger_entries
    where transaction_id = new.transaction_id
    group by currency
    having sum(amount_minor) <> 0
    limit 1;

    if found then
        raise exception 'Ledger transaction % is unbalanced in %: % ', new.transaction_id, unbalanced.currency, unbalanced.total
            using errcode = 'check_violation';
    end if;
    return null;
end;
$$;

create constraint trigger ledger_entries_balanced
    after insert on ledger_entries
    deferrable initially deferred
    for each row execute function ledger_check_balanced();

-- Ledger entries are append-only. Mistakes are fixed with a new, reversing transaction, never by editing history.
create function ledger_reject_change() returns trigger
    language plpgsql as
$$
begin
    raise exception 'ledger_entries is append-only; % is not allowed', tg_op
        using errcode = 'insufficient_privilege';
end;
$$;

create trigger ledger_entries_append_only
    before update or delete on ledger_entries
    for each row execute function ledger_reject_change();

-- Remembers each Idempotency-Key a user sent, so a repeated request returns the first result
-- instead of moving money a second time.
create table idempotency_keys (
    user_id         uuid        not null references users (id),
    idempotency_key text        not null,
    request_hash    text        not null,
    transaction_id  uuid        references transactions (id),
    created_at      timestamptz not null,
    primary key (user_id, idempotency_key)
);

create index idempotency_keys_created_idx on idempotency_keys (created_at);
