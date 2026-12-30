# Deploying

This guide puts CoreLedger online on free plans, without Kafka:

| Part | Host | Built from |
| --- | --- | --- |
| Database | [Neon](https://neon.tech) (PostgreSQL) | – |
| Ledger API | [Render](https://render.com), Docker web service | `backend/ledger-api/Dockerfile` |
| Notification service | Render, Docker web service | `backend/notification-service/Dockerfile` |
| Web app | [Vercel](https://vercel.com) | the `web` folder |
| Card top-ups | [Stripe](https://stripe.com), **test mode only** | – |

Without Kafka, the API posts events to the notification service over HTTP (`EVENTS_TRANSPORT=HTTP`). The delivery guarantees are the same.

## Things to know about free plans

- **Render's free services sleep** after about 15 minutes without visitors and take about a minute to wake. The web app shows a "waking up" screen meanwhile and carries on by itself. Events wait in the outbox until the notification service is awake.
- **Neon's free database pauses** when idle and wakes in under a second.
- Plans change, so check each host's current limits before you start.

## 1. Create the secrets

Every value in `.env.example` is public, so a live server needs its own. Create each one when you need it, and paste it straight into the host's settings. Never put them in the repository.

| Setting | How to create it |
| --- | --- |
| `JWT_PRIVATE_KEY` | `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048` (paste the whole block, including the BEGIN and END lines) |
| `DATA_ENCRYPTION_KEY` | `openssl rand -base64 32` |
| `API_PROXY_SECRET` | `openssl rand -hex 32` |
| `EVENTS_HTTP_SECRET` | `openssl rand -hex 32` |
| `DEMO_STAFF_TOTP_SECRET` | `python3 -c "import base64,os;print(base64.b32encode(os.urandom(20)).decode())"` |
| `ADMIN_PASSWORD`, `DEMO_PASSWORD` | `openssl rand -base64 24` |

On macOS, add `| pbcopy` to a command to copy its output to the clipboard without showing it on screen.

`ADMIN_EMAIL` only identifies the admin at sign-in and never receives mail, so it doesn't have to be a real inbox.

## 2. Database on Neon

1. Create a project in the region closest to your Render services (for example Frankfurt).
2. Open **Connect** and choose the **direct** connection (not the pooled one), because the migrations need it.
3. Turn its parts into three settings:
   - `DATABASE_URL`: `jdbc:postgresql://<host>/<database>?sslmode=require`
   - `DATABASE_USERNAME`: the user
   - `DATABASE_PASSWORD`: the password

Both services use this same database. Each creates its own tables on first start.

## 3. Ledger API on Render

Create a **Web Service** from the GitHub repository with these settings:

| Field | Value |
| --- | --- |
| Language | Docker |
| Root directory | *(empty)* |
| Docker build context directory | `backend` |
| Dockerfile path | `backend/ledger-api/Dockerfile` |
| Health check path | `/actuator/health/readiness` |
| Instance type | Free, in the same region as the database |

Render may preselect a paid instance type, so check that **Free** is chosen before you deploy.

Environment variables:

| Setting | Value |
| --- | --- |
| `APP_ENV` | `production` |
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | from Neon |
| `DATABASE_POOL_SIZE` | `5` (free databases allow few connections) |
| `JWT_PRIVATE_KEY`, `DATA_ENCRYPTION_KEY`, `API_PROXY_SECRET` | from step 1 |
| `EVENTS_TRANSPORT` | `HTTP` |
| `EVENTS_HTTP_URL` | `https://<notification service address>/internal/events` (fill in after step 4) |
| `EVENTS_HTTP_SECRET` | from step 1 |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | from step 1 |
| `DEMO_DATA` | `true` |
| `DEMO_PASSWORD`, `DEMO_STAFF_TOTP_SECRET` | from step 1 |
| `DEMO_RESET_ENABLED` | `true` |
| `PUBLIC_WEB_URL` | `https://<web app address>` (fill in after step 5) |
| `STRIPE_SECRET_KEY` | your Stripe **test** secret key, `sk_test_…` (step 6) |
| `STRIPE_WEBHOOK_SECRET` | from step 6 |
| `JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k -XX:+ExitOnOutOfMemoryError` (keeps Java within the free plan's 512 MB) |

Render sets `PORT` itself, and the API listens on it.

## 4. Notification service on Render

Create a second **Web Service** from the same repository:

| Field | Value |
| --- | --- |
| Language | Docker |
| Docker build context directory | `backend` |
| Dockerfile path | `backend/notification-service/Dockerfile` |
| Health check path | `/actuator/health` |

Environment variables:

| Setting | Value |
| --- | --- |
| `APP_ENV` | `production` |
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | the same as the API |
| `EVENTS_KAFKA_ENABLED` | `false` |
| `EVENTS_HTTP_SECRET` | the same value as the API |
| `LEDGER_JWKS_URI` | `https://<API address>/.well-known/jwks.json` |
| `JAVA_TOOL_OPTIONS` | the same value as the API |

Then go back to the API and set `EVENTS_HTTP_URL` to this service's address.

## 5. Web app on Vercel

Import the repository, set the **root directory** to `web`, and add these environment variables:

| Setting | Value |
| --- | --- |
| `APP_ENV` | `production` |
| `API_URL` | `https://<API address>` |
| `NOTIFICATIONS_URL` | `https://<notification service address>` |
| `API_PROXY_SECRET` | the same value as the API |
| `SESSION_COOKIE_SECURE` | `true` |
| `API_DOCS_URL` | `https://<API address>/swagger-ui.html` |
| `DEMO_CUSTOMER_EMAIL` | `ana.lopez@example.com` |
| `DEMO_CUSTOMER_PASSWORD`, `DEMO_STAFF_PASSWORD` | the API's `DEMO_PASSWORD` |
| `DEMO_STAFF_EMAIL` | `riley.morgan@example.com` |
| `DEMO_STAFF_TOTP_SECRET` | the same value as the API |

Leave `DEMO_CUSTOMER_EMAIL` and `DEMO_STAFF_EMAIL` empty to switch the one-click demo off.

After the first deploy, set the API's `PUBLIC_WEB_URL` to the web app's address.

## 6. Card top-ups with Stripe (test mode)

1. In the Stripe dashboard, make sure **test mode** (sandbox) is on.
2. **Developers → API keys:** copy the **secret key** (`sk_test_…`) into the API's `STRIPE_SECRET_KEY`. A live key (`sk_live_…`) stops the API from starting.
3. **Developers → Webhooks → Add endpoint:**
   - URL: `https://<API address>/api/v1/webhooks/stripe`
   - Event: `checkout.session.completed`
   - Payload style: **Snapshot**, with the API version that matches the `stripe-java` version in `backend/gradle/libs.versions.toml` (listed in that release's notes). The API can't read events sent in another version.
4. Copy the endpoint's **signing secret** (`whsec_…`) into the API's `STRIPE_WEBHOOK_SECRET`.

The webhook lets Stripe confirm a payment even if the customer closes the tab before coming back.

## 7. Check that it works

1. Open the web app. If the API is asleep, the "waking up" screen appears and clears by itself.
2. On the **Live demo** page, enter as Ana and send a small payment. The bell should show a notification within a few seconds.
3. Add money by card with the test card `4242 4242 4242 4242`.
4. Enter as Riley and run a reconciliation in the staff console. Every currency should be balanced.
5. Sign in at `/staff/sign-in` with `ADMIN_EMAIL` and `ADMIN_PASSWORD`, and set up the authenticator app.

If a service doesn't start, read its log: with `APP_ENV=production`, a wrong setting stops the service with a message naming that setting.
