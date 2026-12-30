# CoreLedger

[![CI](https://github.com/arnis-rexhepi/coreledger/actions/workflows/ci.yml/badge.svg)](https://github.com/arnis-rexhepi/coreledger/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

**The core of a digital bank, built the way real ledgers are built.** Customers hold accounts in several currencies, send money to each other, exchange currencies, top up by card and download statements. Bank staff work in a separate, two-factor-protected console where they review payments held by fraud rules and read a complete audit trail.

Every movement of money is recorded with **double-entry bookkeeping**, and the system is built so it can never lose money, never apply a payment twice and never show a wrong balance, even with many payments happening at once.

> **Live demo: [coreledger.vercel.app](https://coreledger.vercel.app)**. All money in CoreLedger is simulated, and card payments run in Stripe's test mode only.
> It runs on free servers that sleep when nobody is using them, so the first visit after a quiet spell can take about a minute to wake up.

![Public website](docs/screenshots/landing.jpg)

## Try it

The demo page signs you in with one click, no sign-up needed:

- **Enter as Ana**: a customer with accounts in several currencies and 90 days of history.
- **Enter as Riley**: a bank operator, who reviews held payments in the staff console.

Some things to try:

1. As Ana, send someone **€5,000 or more**. A fraud rule holds the payment for review.
2. Sign out and enter as Riley. Find the payment in the **review queue** and release or return it.
3. Back as Ana, **add money by card** with Stripe's test card `4242 4242 4242 4242` (any future date, any CVC).
4. Download a **PDF statement**, or create a **"pay me" link** and pay it as another customer.

You can also open your own account. It starts with 1,000 of play money.

| Customer overview | Account with balance history |
| --- | --- |
| ![Customer overview](docs/screenshots/dashboard.jpg) | ![Account page](docs/screenshots/account.jpg) |

| Sending money | Live demo page |
| --- | --- |
| ![Send money](docs/screenshots/send.jpg) | ![Live demo page](docs/screenshots/demo.jpg) |

| Staff sign-in (two-factor every time) | Staff operations console |
| --- | --- |
| ![Staff sign-in](docs/screenshots/staff-sign-in.jpg) | ![Staff console](docs/screenshots/staff.jpg) |

## Features

**For customers**
- Accounts in EUR, USD, GBP and CHF
- Transfers to their own accounts or to any other customer, with the recipient's name shown before sending
- Currency exchange between their own accounts
- Card top-ups through Stripe's hosted payment page (test mode), plus simulated cash deposits and withdrawals
- One-off and recurring scheduled payments
- Saved contacts, quick picks for people paid recently, and shareable "pay me" links
- Transaction history with search and filters, a balance chart, PDF and CSV statements, and a PDF receipt for every payment
- A notification inbox for money in, money out and held payments
- Settings: name, password, optional two-factor sign-in, and a list of signed-in devices
- Light and dark themes, and an app that can be installed on a phone's home screen

**For bank staff**
- A separate console at `/staff` with its own sign-in and a darker look
- Two-factor sign-in every time, and short sessions (15 minutes idle, 8 hours at most)
- Two roles: **operators** review payments and look things up; **administrators** can also freeze, close and change accounts
- A review queue to release or return held payments, with a note to the customer
- A filterable audit log, an event monitor and an on-demand check that the books balance

**Under the hood**
- Daily sending limits, and fraud rules that hold large or rapid payments for review
- Rate limits on sign-in, sign-up and payments
- Events delivered through a transactional outbox to Kafka, or straight to the notification service over HTTP
- A REST API documented with OpenAPI (Swagger UI at `/swagger-ui.html`)

## Tech stack

| Part | Choice |
| --- | --- |
| API | Java 25, Spring Boot 4 (Web MVC, Security, Data JPA, Validation, Actuator) |
| Sign-in | RS256 JWTs with a public key endpoint, rotating refresh tokens, TOTP two-factor with encrypted secrets |
| Database | PostgreSQL 18, Flyway migrations, triggers that enforce the ledger rules |
| Messaging | Kafka (Redpanda locally), transactional outbox, idempotent consumer |
| Payments | Stripe Checkout, test mode only |
| Documents | Apache PDFBox for PDFs, Commons CSV |
| Web | Next.js 16 (App Router), React 19, TypeScript, Tailwind CSS 4, Radix UI, TanStack Query |
| API contract | TypeScript types generated from the OpenAPI spec |
| Tests | JUnit 5, AssertJ, Testcontainers (real PostgreSQL and Redpanda), Vitest, Testing Library |
| Build and CI | Gradle (Kotlin DSL), pnpm, Docker Compose, GitHub Actions |

## Architecture

```mermaid
flowchart LR
    browser([Browser])

    subgraph web [Next.js web app]
        pages[Website, customer app,<br/>staff console]
        bff[Session and API proxy<br/>httpOnly cookies]
    end

    subgraph api [ledger-api · Spring Boot]
        rest[REST API<br/>sign-in, 2FA, rate limits]
        ledger[Ledger<br/>locking, idempotency,<br/>limits, fraud rules]
        relay[Outbox relay]
        jobs[Scheduled payments,<br/>reconciliation, demo reset]
    end

    db[(PostgreSQL<br/>ledger, outbox,<br/>audit log)]
    kafka{{Kafka / Redpanda}}
    notify[notification-service<br/>Spring Boot]
    stripe([Stripe<br/>test mode])

    browser -- HTTPS --> pages
    pages --> bff
    bff -- "Bearer JWT" --> rest
    bff -- "Bearer JWT<br/>(inbox)" --> notify
    rest --> ledger
    rest <-- "card top-ups" --> stripe
    ledger -- "one DB transaction:<br/>entries + balances + event" --> db
    jobs --> ledger
    relay -- "unsent events" --> db
    relay -- publish --> kafka
    relay -. "or HTTP, without Kafka" .-> notify
    kafka -- consume --> notify
    notify -- "processed events,<br/>inbox" --> db
```

- **`backend/ledger-api`** is the bank: accounts, the ledger, sign-in, the audit log and the outbox.
- **`backend/notification-service`** turns ledger events into each customer's inbox.
- **`backend/events`** holds the event formats both services share.
- **`web`** is the Next.js app. The browser only ever talks to it; its server calls the API with the user's token, which lives in an httpOnly cookie that page scripts can't read.

More in [docs/architecture.md](docs/architecture.md).

## Interesting problems I solved

### 1. Books that provably always balance
Every transaction is written as ledger entries whose amounts must add up to zero. The application code makes sure of that, and so does the database, so no code path can get around it:
- A **deferred trigger** checks at commit time that each transaction's entries sum to zero per currency. An unbalanced transaction can't be saved.
- Another trigger makes the entries **append-only**. Mistakes are corrected with a new, reversing transaction, as in real accounting.
- A `CHECK` constraint stops a customer balance from ever going below zero.
- A **reconciliation job** adds up every entry independently and compares the result with each stored balance. Staff see the result in the console.

Code: [`LedgerPoster`](backend/ledger-api/src/main/java/dev/coreledger/ledger/transaction/LedgerPoster.java), [`V2__ledger.sql`](backend/ledger-api/src/main/resources/db/migration/V2__ledger.sql), [`ReconciliationService`](backend/ledger-api/src/main/java/dev/coreledger/ledger/reconciliation/ReconciliationService.java)

### 2. Many payments at once, without wrong balances or deadlocks
Two transfers touching the same account must not both read the old balance. Every money movement locks the accounts involved (`SELECT … FOR UPDATE`), **always in the same order** (by account id). That way a transfer A→B and a transfer B→A at the same moment can't each hold the lock the other one needs.

[`ConcurrencyIT`](backend/ledger-api/src/test/java/dev/coreledger/ledger/concurrency/ConcurrencyIT.java) proves it against a real PostgreSQL:
- 400 random transfers run in parallel between four accounts. Every balance still equals the sum of its entries, and the total is unchanged.
- 60 parallel withdrawals hit an account that can afford only 33. Exactly 33 succeed.
- One payment is sent 25 times at once with the same idempotency key. The money moves once.

### 3. Pressing "Send" twice still sends the money once
If a phone loses signal after "Send", the app retries, and the bank must not pay twice.
- Every money request carries an **`Idempotency-Key`**. The key is claimed in the same database transaction as the payment, so a retry gets the original result back and nothing new is posted.
- The key also stores a **fingerprint of the request**. Reusing a key with a different amount is refused instead of quietly returning the wrong payment.
- The web app ties a key to the payment details: retrying after a timeout reuses it, and changing the amount makes a new one.

Code: [`IdempotencyService`](backend/ledger-api/src/main/java/dev/coreledger/ledger/idempotency/IdempotencyService.java), [`use-idempotency-key.ts`](web/src/lib/use-idempotency-key.ts)

### 4. Events that are never lost and never invented
Saving a payment and then publishing an event can fail in between, either losing the event or announcing a payment that was rolled back. So the event is written to an **outbox table in the same transaction** as the payment, and a relay publishes it afterwards. Several API instances can run the relay safely, because each claims rows with `FOR UPDATE SKIP LOCKED`.

That means an event can arrive **more than once**, so the notification service records each event id in the same transaction as its own work and skips duplicates. Where there is no Kafka (a free hosting plan), the relay posts events to the notification service over HTTP instead, with the same guarantees.

Code: [`OutboxRelay`](backend/ledger-api/src/main/java/dev/coreledger/ledger/outbox/OutboxRelay.java), [`LedgerEventHandler`](backend/notification-service/src/main/java/dev/coreledger/notification/LedgerEventHandler.java)

### 5. Exact money math
Amounts are stored as **whole cents** (`bigint`) and travel through the API as **decimal strings** like `"1250.50"`, never as floating-point numbers. The API accepts only plain decimals with the right number of digits for the currency. The web app adds amounts with `BigInt`. Currency exchange uses `BigDecimal` with banker's rounding, and the rate used is stored with the transaction.

### 6. Fraud holds that keep the books balanced
A held payment can't sit in limbo; it has to be somewhere in the ledger. A flagged transfer moves the money from the sender into a bank-owned **suspense account** straight away, so the sender can't spend it twice and the books still balance. Releasing it moves it on to the recipient; returning it moves it back. Both outcomes are audited, and the customer sees the staff note.

### 7. A staff console that is hard to get into
- **Separate sign-in endpoints.** The customer sign-in refuses staff accounts and the other way round, with the same "email or password is incorrect" answer, so neither page reveals what kind of account an email belongs to.
- **Two-factor on every sign-in.** The password step returns a short-lived, single-use challenge, and only the authenticator code turns it into a session. A staff account can't be used even once without two-factor.
- **Codes can't be replayed**, and two-factor secrets are **encrypted** in the database (AES-256-GCM).
- **Short sessions**, and the browser signs staff out after 15 minutes without a person using the page.

Code: [`AuthService`](backend/ledger-api/src/main/java/dev/coreledger/ledger/auth/AuthService.java), [`Totp`](backend/ledger-api/src/main/java/dev/coreledger/ledger/auth/twofactor/Totp.java), tests in [`StaffAndTwoFactorIT`](backend/ledger-api/src/test/java/dev/coreledger/ledger/auth/StaffAndTwoFactorIT.java)

### 8. Card top-ups that add money exactly once
A card payment happens on Stripe's page and comes back two ways, in any order, more than once or not at all: the customer's browser returning, and Stripe's own signed callback (a webhook).
- **The browser isn't trusted.** The API asks Stripe itself whether the payment succeeded, for exactly the amount and currency that was started.
- **Once only.** The top-up is saved before the customer leaves for Stripe, and crediting locks it first. [`CardTopUpIT`](backend/ledger-api/src/test/java/dev/coreledger/ledger/topup/CardTopUpIT.java) fires three returns and three callbacks at the same moment, and the money arrives once.
- **No lock is held while waiting for Stripe**, so a slow answer never blocks an account.
- **No real cards, ever.** The API refuses to start with a Stripe live key.

Code: [`CardTopUpService`](backend/ledger-api/src/main/java/dev/coreledger/ledger/topup/CardTopUpService.java), [`StripeCardPayments`](backend/ledger-api/src/main/java/dev/coreledger/ledger/topup/StripeCardPayments.java)

### 9. Payment links that can't be paid twice
A "pay me" link can reach several people, and two might press "Pay" in the same second. Paying locks the request first; the second payer waits, then finds it already paid. The test sends six payers at one link at once, and exactly one payment goes through. The links themselves are 128 random bits, so they can't be guessed.

Code: [`PaymentRequestService`](backend/ledger-api/src/main/java/dev/coreledger/ledger/request/PaymentRequestService.java)

### 10. A public demo that one visitor can't spoil for the next
Everyone who enters as Ana or Riley shares the same user:
- The API refuses to change a demo user's password, two-factor or name, so one visitor can't lock everyone else out.
- Anyone can be Riley, so Riley must not see people who signed up for real. For them it gets a first name and initial, a masked email and no IP addresses. Real staff still see everything.
- The demo operator still goes through the real two-factor path: the web server computes the code, so there is no bypass.
- A nightly job puts the demo data back. If the free server was asleep at that time, it catches up as soon as it wakes.

Code: [`StaffPrivacy`](backend/ledger-api/src/main/java/dev/coreledger/ledger/admin/StaffPrivacy.java), [`DemoReset`](backend/ledger-api/src/main/java/dev/coreledger/ledger/bootstrap/DemoReset.java), tests in [`DemoStaffPrivacyIT`](backend/ledger-api/src/test/java/dev/coreledger/ledger/admin/DemoStaffPrivacyIT.java)

## Running it locally

You need **Docker**. Then:

```bash
cp .env.example .env
```

```bash
docker compose up --build
```

Open http://localhost:3000 and choose **Live demo**. Staff sign in at http://localhost:3000/staff/sign-in with `ADMIN_EMAIL` and `ADMIN_PASSWORD` from `.env`; the first sign-in sets up an authenticator app.

| What | Where |
| --- | --- |
| Web app | http://localhost:3000 |
| API docs (Swagger UI) | http://localhost:8080/swagger-ui.html |
| PostgreSQL | `localhost:5432` (user and password `coreledger`) |
| Kafka (Redpanda) | `localhost:19092` |

All ports are reachable from your own computer only. If one is already taken, change `WEB_PORT`, `API_PORT`, `POSTGRES_PORT` or `KAFKA_PORT` in `.env`.

Card top-ups stay off until you put a Stripe **test** secret key in `STRIPE_SECRET_KEY`.

### Without Docker for the apps

For working on the code you need JDK 25, Node 26 and pnpm. Start only the database and Kafka in Docker, then each app in its own terminal:

```bash
docker compose up -d postgres redpanda
```

```bash
cd backend && set -a && source ../.env && set +a && ./gradlew :ledger-api:bootRun
```

```bash
cd backend && set -a && source ../.env && set +a && ./gradlew :notification-service:bootRun
```

```bash
cd web && pnpm install && set -a && source ../.env && set +a && pnpm dev
```

## Tests and checks

```bash
cd backend && ./gradlew build
```

This checks formatting, compiles with warnings treated as errors, and runs the unit and integration tests. The integration tests start real PostgreSQL and Redpanda containers, so Docker must be running.

```bash
cd web && pnpm lint && pnpm typecheck && pnpm test && pnpm build
```

When the API changes, regenerate the web app's types from the OpenAPI spec (written during the backend build):

```bash
cd web && pnpm api:types
```

GitHub Actions runs all of this on every push and pull request, and fails if the generated types are out of date.

## Project layout

```
backend/
  ledger-api/             the bank: accounts, ledger, sign-in, outbox, statements, card top-ups
  notification-service/   turns ledger events into each customer's inbox
  events/                 event formats shared by both services
web/                      Next.js app: website, customer app, staff console, session proxy
config/                   Redpanda start-up settings (usage reporting off)
docs/                     architecture, decisions, security, deploying, screenshots
compose.yaml              the whole stack in Docker
.github/workflows/ci.yml  CI pipeline
```

## Documentation

- [Architecture](docs/architecture.md): the services, how money moves, the database and events
- [Design decisions](docs/decisions.md): each important choice, why it was made and what it costs
- [Security](docs/security.md): how accounts, sessions, staff access and the public demo are protected
- [Deploying](docs/deploying.md): a free live setup, step by step

## License

[MIT](LICENSE)
