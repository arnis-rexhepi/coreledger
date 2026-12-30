-- Bank staff come in two levels: operators review payments and look things up,
-- admins can also change accounts (freeze, close, limits).
alter table users drop constraint users_role_check;
alter table users add constraint users_role_check check (role in ('CUSTOMER', 'OPERATOR', 'ADMIN'));

-- Two-factor sign-in with an authenticator app. Secrets are stored encrypted, never in plain text.
alter table users
    add column totp_secret         text,
    add column totp_enabled_at     timestamptz,
    -- A secret the user is setting up from their settings page; it becomes totp_secret once confirmed.
    add column totp_pending_secret text,
    -- The last 30-second time window a code was accepted for, so the same code can't be used twice.
    add column totp_last_step      bigint,
    add column password_changed_at timestamptz;

alter table audit_log drop constraint audit_log_actor_role_check;
alter table audit_log add constraint audit_log_actor_role_check
    check (actor_role in ('CUSTOMER', 'OPERATOR', 'ADMIN', 'SYSTEM', 'ANONYMOUS'));

-- All refresh tokens of one family belong to one sign-in, which the user sees as a "session".
-- These columns let them see where they are signed in, and let staff sessions have a hard time limit.
alter table refresh_tokens
    add column session_started_at timestamptz,
    add column user_agent         text,
    add column ip_address         text;
update refresh_tokens set session_started_at = created_at;
alter table refresh_tokens alter column session_started_at set not null;

-- A sign-in that has passed the password check and now waits for a two-factor code.
-- Only a hash of the token is stored, like refresh tokens.
create table login_challenges (
    id             uuid primary key,
    user_id        uuid        not null references users (id),
    token_hash     text        not null unique,
    purpose        text        not null check (purpose in ('VERIFY', 'ENROLL')),
    -- For ENROLL: the new secret (encrypted). It is only saved on the user once a code matches.
    pending_secret text,
    attempts       int         not null default 0,
    expires_at     timestamptz not null,
    consumed_at    timestamptz,
    created_at     timestamptz not null
);

create index login_challenges_user_idx on login_challenges (user_id);
