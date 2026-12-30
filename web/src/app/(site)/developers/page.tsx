import type { Metadata } from "next";
import { PageIntro } from "@/components/site/page-intro";
import { Button } from "@/components/ui/button";
import { serverEnv } from "@/lib/server/env";

export const metadata: Metadata = {
  title: "Developers",
  description: "The CoreLedger API, its events and how the system is put together.",
};

const PARTS = [
  {
    name: "Ledger API",
    tech: "Java · Spring Boot · PostgreSQL",
    body: "Accounts, transfers, exchange, schedules, statements, fraud rules and the staff endpoints. The only service that writes to the ledger.",
  },
  {
    name: "Notification service",
    tech: "Java · Spring Boot",
    body: "Reads ledger events and writes each customer's inbox. Skips events it has already seen, so a redelivery never sends a message twice.",
  },
  {
    name: "Web app",
    tech: "Next.js · React · TypeScript",
    body: "The website, the customer app and the staff console. Its server holds the session and calls the services on the visitor's behalf.",
  },
  {
    name: "Event stream",
    tech: "Kafka (Redpanda)",
    body: "Events are written to an outbox table in the same database transaction as the money, then published in order. None are lost if Kafka is down.",
  },
];

const EVENTS = [
  ["AccountOpened", "A customer or staff member opened an account."],
  ["AccountStatusChanged", "Staff froze, unfroze or closed an account."],
  ["TransactionCompleted", "A transfer, exchange, deposit or withdrawal was booked."],
  ["TransactionHeld", "A payment is waiting for a staff review."],
  ["TransactionReviewed", "Staff released a held payment or returned it to the sender."],
  ["ScheduledTransferFailed", "A scheduled payment could not be made, for example for lack of funds."],
] as const;

const EXAMPLE = `POST /api/v1/transfers
Authorization: Bearer <access token>
Idempotency-Key: 6f1c2d0e-8a4b-4d7e-9b7a-2f3c1e5a9d10
Content-Type: application/json

{
  "sourceAccountId": "4c0b…",
  "destinationAccountNumber": "CL68 4402 1937 5520 8814",
  "amount": "42.50",
  "description": "Dinner"
}`;

/** For developers: the parts of the system, the API and the events it publishes. */
export default function DevelopersPage() {
  const docs = serverEnv().apiDocsUrl;
  return (
    <div className="mx-auto max-w-6xl px-6 py-16 lg:py-20">
      <PageIntro eyebrow="Developers" title="A ledger you can read the source of">
        <p>
          Every feature in the app goes through a documented REST API. Amounts are decimal strings, never
          floating-point numbers, and every request that moves money takes an idempotency key.
        </p>
      </PageIntro>
      {docs && (
        <div className="mt-8">
          <Button asChild variant="secondary">
            <a href={docs} rel="noreferrer">
              Open the API reference
            </a>
          </Button>
        </div>
      )}

      <section className="mt-16">
        <h2 className="text-lg font-semibold tracking-tight">How it fits together</h2>
        <ul className="mt-6 grid gap-px overflow-hidden rounded-lg border border-rule bg-rule sm:grid-cols-2">
          {PARTS.map((part) => (
            <li key={part.name} className="bg-surface p-6">
              <p className="text-[0.9375rem] font-semibold tracking-tight">{part.name}</p>
              <p className="mt-0.5 font-mono text-xs text-muted">{part.tech}</p>
              <p className="mt-3 text-[0.8125rem] leading-relaxed text-ink-soft">{part.body}</p>
            </li>
          ))}
        </ul>
      </section>

      <section className="mt-16 grid gap-10 lg:grid-cols-2">
        <div>
          <h2 className="text-lg font-semibold tracking-tight">Sending money</h2>
          <p className="mt-2 text-sm leading-relaxed text-ink-soft">
            Send the same idempotency key again and you get the first answer back, not a second payment.
          </p>
          <pre className="mt-4 overflow-x-auto rounded-lg border border-rule bg-canvas p-4 font-mono text-xs leading-relaxed text-ink">
            {EXAMPLE}
          </pre>
        </div>
        <div>
          <h2 className="text-lg font-semibold tracking-tight">Events</h2>
          <p className="mt-2 text-sm leading-relaxed text-ink-soft">
            Published to Kafka with the event id and type in the message headers, so consumers can skip
            duplicates without reading the body.
          </p>
          <dl className="mt-4 divide-y divide-rule rounded-lg border border-rule">
            {EVENTS.map(([name, meaning]) => (
              <div
                key={name}
                className="grid gap-1 px-4 py-3 sm:grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] sm:gap-4"
              >
                <dt className="font-mono text-xs text-ink">{name}</dt>
                <dd className="text-[0.8125rem] text-ink-soft">{meaning}</dd>
              </div>
            ))}
          </dl>
        </div>
      </section>
    </div>
  );
}
