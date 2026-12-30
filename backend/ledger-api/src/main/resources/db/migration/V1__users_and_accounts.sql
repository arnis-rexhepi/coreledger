-- People who can sign in: customers and bank staff.
create table users (
    id                    uuid primary key,
    email                 text        not null,
    password_hash         text        not null,
    full_name             text        not null,
    role                  text        not null check (role in ('CUSTOMER', 'ADMIN')),
    failed_login_attempts int         not null default 0,
    locked_until          timestamptz,
    created_at            timestamptz not null,
    updated_at            timestamptz not null
);

-- Emails are compared without case, so "Ana@x.com" and "ana@x.com" are the same user.
create unique index users_email_uq on users (lower(email));

-- Long-lived tokens used to get a new access token. Only a hash is stored,
-- so a leaked database backup can't be used to sign in.
create table refresh_tokens (
    id          uuid primary key,
    user_id     uuid        not null references users (id),
    token_hash  text        not null unique,
    family_id   uuid        not null,
    expires_at  timestamptz not null,
    -- Set when the token is swapped for a new one. revoked_at is set on sign-out or suspected theft.
    rotated_at  timestamptz,
    revoked_at  timestamptz,
    created_at  timestamptz not null
);

create index refresh_tokens_user_idx on refresh_tokens (user_id);
create index refresh_tokens_family_idx on refresh_tokens (family_id);

-- Currencies the bank supports. minor_units is the number of decimals (2 for EUR = cents).
create table currencies (
    code        char(3)  primary key,
    name        text     not null,
    minor_units smallint not null check (minor_units between 0 and 4)
);

insert into currencies (code, name, minor_units) values
    ('EUR', 'Euro', 2),
    ('USD', 'US Dollar', 2),
    ('GBP', 'Pound Sterling', 2),
    ('CHF', 'Swiss Franc', 2);

-- Customer accounts plus the bank's own internal (SYSTEM) accounts.
-- balance_minor is a cached copy of the sum of the account's ledger entries, kept in sync
-- in the same database transaction so reading a balance is a single row lookup.
create table accounts (
    id              uuid primary key,
    account_number  text        not null unique,
    kind            text        not null check (kind in ('CUSTOMER', 'SYSTEM')),
    system_role     text        check (system_role in ('CASH', 'SUSPENSE', 'FX')),
    customer_id     uuid        references users (id),
    name            text        not null,
    currency        char(3)     not null references currencies (code),
    status          text        not null check (status in ('ACTIVE', 'FROZEN', 'CLOSED')),
    balance_minor   bigint      not null default 0,
    daily_limit_minor bigint    not null check (daily_limit_minor >= 0),
    status_reason   text,
    created_at      timestamptz not null,
    updated_at      timestamptz not null,

    -- A customer account always has an owner and no system role; a system account the opposite.
    constraint accounts_kind_chk check (
        (kind = 'CUSTOMER' and customer_id is not null and system_role is null)
        or (kind = 'SYSTEM' and customer_id is null and system_role is not null)
    ),

    -- Last line of defence: customer money can never go below zero, even if application code has a bug.
    -- System accounts may be negative (e.g. CASH goes negative as customers deposit money).
    constraint accounts_no_overdraft_chk check (kind = 'SYSTEM' or balance_minor >= 0)
);

create index accounts_customer_idx on accounts (customer_id);
create unique index accounts_system_role_uq on accounts (system_role, currency) where kind = 'SYSTEM';
