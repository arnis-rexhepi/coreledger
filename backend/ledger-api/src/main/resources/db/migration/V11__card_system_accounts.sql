-- Card top-ups get their own bank account per currency, so money paid in by card is kept apart
-- from cash and the history can say where it came from.
alter table accounts drop constraint accounts_system_role_check;
alter table accounts add constraint accounts_system_role_check
    check (system_role in ('CASH', 'SUSPENSE', 'FX', 'CARD'));

insert into accounts (id, account_number, kind, system_role, customer_id, name, currency, status, balance_minor, daily_limit_minor, created_at, updated_at)
select gen_random_uuid(),
       'SYS-CARD-' || c.code,
       'SYSTEM',
       'CARD',
       null,
       'Card ' || c.code,
       c.code,
       'ACTIVE',
       0,
       0,
       now(),
       now()
from currencies c;
