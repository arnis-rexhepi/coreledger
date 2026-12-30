# Design decisions

The important choices in CoreLedger, why each was made, and what it costs.

## Money and the ledger

**Money is stored as whole cents, and sent as decimal strings.**
Amounts are `bigint` minor units in the database and strings like `"1250.50"` in the API. Integer math can't drift the way floating point does, and a string survives JSON without being rounded on the way.
*Cost:* every client has to format and add amounts carefully. The web app uses `BigInt` for this.

**The ledger rules are enforced by the database as well as the code.**
A deferred trigger rejects unbalanced transactions, another rejects changes to past entries, and a check stops customer balances going below zero. A bug in one code path can't corrupt the books.
*Cost:* the rules exist in two places, and the nightly demo reset has to empty the ledger with `TRUNCATE`, the one deliberate way around the append-only trigger.

**Accounts are locked in a fixed order instead of retrying on conflict.**
Every money movement locks its accounts (`SELECT … FOR UPDATE`), sorted by id. Money movement is a busy, contended write, so locking is simpler and more predictable than optimistic retries, and the fixed order rules out deadlocks.
*Cost:* the bank's own accounts (such as `CASH EUR`) take part in many transactions, so deposits in one currency queue behind each other. That's fine at this scale; a real bank would split these accounts or post to them in the background.

**Held payments move into a suspense account.**
A payment held by a fraud rule leaves the sender's account immediately and waits in a bank-owned `SUSPENSE` account. The money is always somewhere in the balanced ledger, and the sender can't spend it twice.

**Money from outside the bank comes from a named bank account.**
Cash deposits and welcome money come from `CASH`, card top-ups from `CARD`. Each source can be reconciled on its own, and the history can say where money came from.

**Welcome money and paid links are ordinary transactions.**
Welcome money is a normal deposit written in the same transaction as the sign-up. Paying a "pay me" link is a normal transfer behind a lock on the request. Every existing rule (limits, fraud holds, idempotency, the audit log) applies without special cases.

## Reliability

**Every money request needs an idempotency key.**
The key is claimed in the same database transaction as the payment, together with a fingerprint of the request. A retry gets the original answer; a reused key with different details is refused.

**Events go through a transactional outbox.**
The event is written in the same transaction as the change, then delivered by a relay. Nothing is lost and nothing is announced that didn't happen. Delivery is at least once, so the notification service skips events it has already handled.
*Cost:* events arrive a fraction of a second later than a direct publish would.

**Events can travel over HTTP when there is no Kafka.**
Free hosting plans don't include Kafka, so the relay can post events straight to the notification service instead. The outbox and the duplicate check work the same way, so the guarantees don't change.

**Sleeping free servers are part of the design.**
Free servers stop after a while without visitors and take about a minute to start. The web app shows a "waking up" screen instead of errors, and the API remembers its last demo reset, so a reset missed while asleep runs as soon as it wakes, before the first visitor gets in.

## Sign-in and security

**Next.js acts as a backend-for-frontend.**
The browser only talks to the web app, which keeps the tokens in httpOnly cookies. Page scripts can never read a token, changes are checked against the request's `Origin`, and the half-finished two-factor sign-in also lives in an httpOnly cookie.
*Cost:* every API call takes one extra hop through the web server.

**Refresh tokens rotate, with a short grace period.**
Using a refresh token replaces it. If an old one is used again after 20 seconds, the whole session is revoked, because that looks like a stolen token. The grace period stops two browser tabs that refresh at the same moment from signing the user out.

**Staff use `/staff` rather than their own subdomain.**
A path works without a custom domain. The separate sign-in endpoints, roles, two-factor and short sessions give the separation that matters; a subdomain can follow once there is a domain.

**Two-factor codes are computed by code written for this project.**
The TOTP algorithm is under 100 lines and tested against the official RFC 6238 test values, which keeps dependencies small. QR codes use `uqr`, which has no dependencies of its own and is drawn as SVG.

**Rate limits are kept in memory.**
Token buckets per IP address or per user are enough for one API instance.
*Cost:* several instances would need a shared store such as Redis.

**The visitor's IP is trusted only with a shared secret.**
The API believes the IP address the web app passes on only when the request carries the proxy secret, so a faked `X-Forwarded-For` header can't dodge rate limits or put a false address in the audit log.

**`APP_ENV=production` makes every service strict about secrets.**
Locally the API fills in missing secrets so `docker compose up` just works. On a live server that would be dangerous, and every example value is public, so in production each service refuses to start with a secret that is missing, published or too short. The error names the setting, never its value.

## The public demo

**Demo users are flagged in the database.**
Every visitor shares them, so the API refuses changes to their password, two-factor and name.

**The shared demo operator sees real customers masked.**
Anyone can enter the demo as a bank operator, so for people who signed up for real it sees only a first name and initial and a masked email, with no typed-in text and no IP addresses. Demo customers and real staff see everything. The rule lives in one class, `StaffPrivacy`, so no staff screen can forget it.

**Account nicknames stay private.**
Another customer's account nickname ("Savings for Lisbon") is never shown in a transfer, only the holder's name.

## Payments

**Card top-ups use Stripe's hosted page.**
Card numbers never reach CoreLedger, so there is no card data to protect, and no publishable key is needed. The API accepts only test keys, asks Stripe itself whether each payment succeeded, and never sends the customer's email to Stripe.
*Cost:* the customer leaves the app briefly to pay.

## Web app

**The theme is kept in a cookie, and colours use CSS `light-dark()`.**
The server renders the right theme straight away, so there's no flash of the wrong colours and no extra script, and each colour is defined once.

**The installable app has no service worker.**
A bank shouldn't keep account data in an offline cache, and browsers no longer need a service worker to offer installation.

**One repository, without Turborepo or Nx.**
There is only one JavaScript app, and Gradle already handles the Java modules.

**ESLint 9 and TypeScript 6.**
The Next.js lint plugins don't support the newest major versions of either yet.
