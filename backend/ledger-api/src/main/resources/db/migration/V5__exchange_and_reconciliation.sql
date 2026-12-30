-- Exchange rates, stored as "1 base = rate quote". Rates are kept exact as numeric, never float.
create table exchange_rates (
    base_currency  char(3)         not null references currencies (code),
    quote_currency char(3)         not null references currencies (code),
    rate           numeric(20, 10) not null check (rate > 0),
    updated_at     timestamptz     not null,
    primary key (base_currency, quote_currency),
    check (base_currency <> quote_currency)
);

insert into exchange_rates (base_currency, quote_currency, rate, updated_at) values
    ('EUR', 'USD', 1.0842000000, now()),
    ('EUR', 'GBP', 0.8361000000, now()),
    ('EUR', 'CHF', 0.9395000000, now()),
    ('USD', 'EUR', 0.9223390518, now()),
    ('USD', 'GBP', 0.7711676812, now()),
    ('USD', 'CHF', 0.8665375392, now()),
    ('GBP', 'EUR', 1.1960291831, now()),
    ('GBP', 'USD', 1.2967348403, now()),
    ('GBP', 'CHF', 1.1236694175, now()),
    ('CHF', 'EUR', 1.0643959553, now()),
    ('CHF', 'USD', 1.1539965940, now()),
    ('CHF', 'GBP', 0.8899414582, now());

-- Each run of the job that proves the books balance.
create table reconciliation_runs (
    id                uuid primary key,
    started_at        timestamptz not null,
    finished_at       timestamptz not null,
    status            text        not null check (status in ('BALANCED', 'MISMATCH')),
    entries_checked   bigint      not null,
    accounts_checked  bigint      not null,
    currency_totals   jsonb       not null,
    mismatches        jsonb       not null,
    triggered_by      text        not null
);

create index reconciliation_runs_started_idx on reconciliation_runs (started_at desc);

-- The bank's internal accounts, one of each kind per currency:
--   CASH     money entering or leaving the bank (deposits and withdrawals)
--   SUSPENSE money held while a flagged transaction waits for review
--   FX       the bank's side of currency exchanges
insert into accounts (id, account_number, kind, system_role, customer_id, name, currency, status, balance_minor, daily_limit_minor, created_at, updated_at)
select gen_random_uuid(),
       'SYS-' || r.role || '-' || c.code,
       'SYSTEM',
       r.role,
       null,
       initcap(r.role) || ' ' || c.code,
       c.code,
       'ACTIVE',
       0,
       0,
       now(),
       now()
from currencies c
cross join (values ('CASH'), ('SUSPENSE'), ('FX')) as r(role);
