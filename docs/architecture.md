# Architecture

CoreLedger has three running parts and one database:

| Part | What it does |
| --- | --- |
| **web** (Next.js) | The public website, the customer app and the staff console. Its server also holds each visitor's session and passes their requests on to the API. |
| **ledger-api** (Spring Boot) | The bank itself: customers, accounts, the ledger, sign-in, fraud rules, statements, card top-ups and the audit log. |
| **notification-service** (Spring Boot) | Reads what happened in the ledger and writes a message into each customer's inbox. |
| **PostgreSQL** | One database. The ledger API and the notification service each have their own schema and their own migrations. |

Locally, Kafka (Redpanda) carries events from the ledger API to the notification service. On a free host without Kafka, the ledger API posts the same events to the notification service over HTTP.

## How a request travels

```mermaid
sequenceDiagram
    participant B as Browser
    participant W as web (Next.js server)
    participant A as ledger-api
    participant D as PostgreSQL

    B->>W: POST /api/v1/transfers (session cookie)
    W->>W: check the Origin header, read the token from the httpOnly cookie
    W->>A: POST /api/v1/transfers (Bearer token, Idempotency-Key)
    A->>D: one transaction: lock accounts, post entries, update balances, write outbox event
    D-->>A: commit (the database checks the entries balance)
    A-->>W: 201 Created
    W-->>B: 201 Created
```

- **The browser never talks to the API directly.** It only knows the web app, which keeps the sign-in tokens in httpOnly cookies. Page scripts can't read them, so a script injected into a page can't steal a session.
- **The web server adds what the API needs:** the user's access token, and a shared secret that lets the API trust the visitor's IP address (for rate limits and the audit log).
- **Tokens refresh by themselves.** When an access token is about to expire, the web server swaps the refresh token for a new pair before passing the request on.

## Inside the ledger API

The code is grouped by feature, under `backend/ledger-api/src/main/java/dev/coreledger/ledger/`:

| Package | Responsibility |
| --- | --- |
| `auth`, `security`, `user` | Sign-up, sign-in, refresh tokens, two-factor, staff sign-in, rate limits, the signed-in user |
| `account` | Opening, naming, freezing and closing accounts; the bank's own accounts; row locking |
| `transaction` | Deposits, withdrawals, transfers and exchanges; ledger posting; fraud holds and staff review |
| `idempotency` | Making sure a repeated request moves money only once |
| `risk` | Fraud rules (large amount, too many payments in a short time) |
| `exchange` | Currency exchange rates |
| `schedule` | One-off and recurring scheduled payments |
| `payee`, `request` | Saved contacts and "pay me" links |
| `topup` | Card top-ups through Stripe |
| `statement` | PDF and CSV statements, and PDF receipts |
| `outbox` | Writing events with each change, and relaying them to Kafka or HTTP |
| `audit` | The audit log |
| `reconciliation` | Checking that every balance matches its entries |
| `admin` | Staff endpoints, and hiding real customers' details from the shared demo operator |
| `bootstrap` | The first admin account, demo data and the nightly demo reset |
| `config` | Settings, and the safety checks that run when the API starts in production |

### Background jobs

| Job | When | What it does |
| --- | --- | --- |
| Outbox relay | every half second | Sends events that haven't been delivered yet |
| Scheduled payments | every minute | Makes the payments that have come due |
| Reconciliation | every night at 02:15 | Adds up every entry and compares it with each stored balance |
| Demo reset | every night at 03:00, if switched on | Puts the demo data back, and catches up after a missed night |

## How money is recorded

Every movement of money is a **transaction** with two or more **ledger entries**. Each entry adds to or takes from one account, and the entries of a transaction always add up to zero in each currency. An account's balance is the sum of its entries. It is also stored on the account so reading it is fast, and each entry stores the balance right after it, which powers statements and the balance chart.

Money that enters or leaves the bank needs a bank account on the other side, so the bank keeps four of its own accounts in each currency:

| Bank account | Used for |
| --- | --- |
| `CASH` | Simulated cash deposits and withdrawals, and welcome money |
| `CARD` | Card top-ups paid through Stripe |
| `SUSPENSE` | Payments held for review, until staff release or return them |
| `FX` | The bank's side of currency exchanges |

Some examples:

| What happens | Entries |
| --- | --- |
| Ana tops up €25 by card | `CARD EUR` −25, Ana's account +25 |
| Ana sends Ben €40 | Ana −40, Ben +40 |
| Ana exchanges €100 into $108.42 | Ana's EUR −100, `FX EUR` +100, `FX USD` −108.42, Ana's USD +108.42 |
| Ana sends €6,000 and it is held | Ana −6,000, `SUSPENSE EUR` +6,000. Released: `SUSPENSE EUR` −6,000, recipient +6,000 |

Bank accounts may go below zero (that shows how much money has come in from outside); customer accounts never can.

## The database

Ledger API tables (schema `public`):

| Table | Holds |
| --- | --- |
| `users`, `refresh_tokens`, `login_challenges` | People, their sessions, and the half-finished sign-ins waiting for a two-factor code |
| `currencies`, `accounts` | Supported currencies, and customer and bank accounts |
| `transactions`, `ledger_entries` | The ledger. Entries can only be added, never changed or deleted. |
| `idempotency_keys` | One row per money request, with the result to replay |
| `exchange_rates` | The rates used for currency exchange |
| `scheduled_transfers` | Future and recurring payments |
| `payees`, `payment_requests` | Saved contacts and "pay me" links |
| `card_top_ups` | Each card top-up and its Stripe session |
| `outbox_events` | Events waiting to be delivered |
| `audit_log` | Every action, who did it and when |
| `reconciliation_runs` | Results of each balance check |

Notification service tables (schema `notification`): `processed_events` (events already handled, so duplicates are skipped), `notifications` (each customer's inbox) and `dead_letter_events` (events that kept failing, kept for inspection).

The rules that matter most live in the database as well as the code: a trigger rejects any transaction whose entries don't balance, another rejects changes to past entries, and a check stops a customer balance from going below zero. See [`V2__ledger.sql`](../backend/ledger-api/src/main/resources/db/migration/V2__ledger.sql).

## Events

When money moves, the ledger API writes an event in the same database transaction. The event formats live in [`backend/events`](../backend/events/src/main/java/dev/coreledger/events), shared by both services:

| Event | Sent when |
| --- | --- |
| `AccountOpened`, `AccountStatusChanged` | An account is opened, frozen, unfrozen or closed |
| `TransactionCompleted` | Money finished moving |
| `TransactionHeld` | A fraud rule held a payment for review |
| `TransactionReviewed` | Staff released or returned a held payment |
| `ScheduledTransferFailed` | A scheduled payment couldn't be made |

The outbox relay delivers them **at least once**, so the notification service records each event id and skips any it has already handled.

## The web app

Under `web/src/`:

| Folder | Holds |
| --- | --- |
| `app/(site)` | Public pages: home, live demo, Security, Developers, Privacy and Terms |
| `app/(auth)` | Customer sign-in and sign-up |
| `app/(customer)` | The customer app: dashboard, accounts, activity, send, exchange, scheduled payments, requests, statements, settings |
| `app/staff` | Staff sign-in and the staff console |
| `app/pay/[code]` | The page a "pay me" link opens |
| `app/api` | The session endpoints and the proxy that passes requests on to the services |
| `components` | Screens and shared interface pieces |
| `lib` | The API client, query hooks, money formatting, and server-only code in `lib/server` |

The API's TypeScript types in `lib/api/schema.d.ts` are generated from the API's OpenAPI spec, so the web app can't drift from what the API really accepts. CI fails if they are out of date.
