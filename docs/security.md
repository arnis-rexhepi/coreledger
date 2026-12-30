# Security

CoreLedger handles pretend money, but it is built the way a bank would protect real money. This page explains what is protected, and how.

## Customers can only reach their own money

- Every request is checked on the server: a customer can see and move only their own accounts. Someone else's account answers **404 Not Found** rather than 403, so its existence isn't revealed.
- Staff endpoints need a staff role, and changing accounts (freeze, close, limits) needs the `ADMIN` role. These checks are covered by tests.
- Every input is validated by the API, whatever the web app has already checked: amounts must be plain decimals with the right number of digits, and every text field has a length limit.

## Sign-in and sessions

- **Passwords** are stored only as salted bcrypt hashes. Customer passwords need at least 10 characters, staff passwords at least 12.
- **Lockout:** five wrong passwords lock the account for 15 minutes. An unknown email gets the same answer as a wrong password, so the sign-in page doesn't reveal who has an account.
- **Tokens:** sign-in gives a short-lived access token (15 minutes, signed with RS256) and a refresh token. Refresh tokens are stored only as hashes, and each use replaces them. If an old one is used again, the whole session is revoked, because that looks like a stolen token.
- **Cookies:** the web app keeps the tokens in httpOnly, SameSite cookies, so scripts in the page can't read them. Requests that change something must come from the app's own address (a check against cross-site request forgery).
- **Two-factor sign-in** with an authenticator app is optional for customers. The secrets are encrypted in the database with AES-256-GCM.
- **Devices:** customers can see where they are signed in and sign out any device.

## Staff access

Staff can do far more than customers, so their way in is separate and stricter:

- Their own sign-in page and endpoints at `/staff`. The customer sign-in refuses staff accounts, and the staff sign-in refuses customers.
- **Two-factor on every sign-in, always.** A new staff member must set up an authenticator app before their first session. A code can't be used twice.
- **Short sessions:** 5-minute access tokens, sign-out after 15 minutes without activity, and 8 hours at most. The browser also signs out when no person has used the page for 15 minutes.
- **Two roles:** operators review payments and look things up; only administrators can change accounts.
- **Everything is logged:** sign-ins, payments, reviews, freezes and limit changes go into an audit log with who, when and from which IP address.

## Abuse protection

- **Rate limits** on sign-in, sign-up, token refresh and payments, per IP address or per signed-in user.
- The API trusts the visitor IP address passed on by the web app only when the request carries a shared secret, so a faked `X-Forwarded-For` header can't dodge the limits or write a false address into the audit log.
- **Daily sending limits** per account, and **fraud rules** that hold large or rapid payments for a person to review.

## The public demo

Anyone can use the demo, so it has its own protections:

- Demo users can't change their password, two-factor or name, so one visitor can't lock out the next. The device list shows only the visitor's own session.
- Anyone can be the demo bank operator, so it **can't see real people's details**. For anyone who signed up for real it sees a first name and initial and a masked email, with no typed-in text and no IP addresses. Search finds only demo customers, and real customers' account pages answer "not found".
- The demo operator still signs in with a real two-factor code, computed by the web server, so there is no bypass to abuse.
- A nightly job puts the demo data back.

## Card payments

- Card details are typed only into **Stripe's own page**. They never reach CoreLedger.
- The API **refuses to start with a Stripe live key**, so it can only ever run in test mode.
- Money is added only after the API asks Stripe directly whether the payment succeeded, for exactly the amount that was started. Each payment can add money once.
- Stripe's callbacks (webhooks) must carry a valid Stripe signature.
- The customer's email is not sent to Stripe.

## Secrets and live servers

- No secret is in the repository. `.env.example` contains only example values, and everyone can read them.
- With `APP_ENV=production`, the API, the notification service and the web app **refuse to start** if a secret is missing, still an example value, or too short. The error names the setting, never its value, so logs can't leak a secret.
- In production the web app also requires `https://` addresses and secure cookies.
- Web pages are sent with strict security headers: no framing by other sites, no content-type sniffing, HTTPS only, and camera, microphone, location and payment features turned off.

## Running it locally

Docker publishes every port on `127.0.0.1` only, so the local database, Kafka, API and web app can't be reached from other devices on your network. Redpanda's usage reporting is switched off.

## Reporting a problem

If you find a security problem, please report it privately through the repository's **Security** tab ("Report a vulnerability") rather than opening a public issue.
