import type { Metadata } from "next";
import { PageIntro, SectionHeading } from "@/components/site/page-intro";
import { Button } from "@/components/ui/button";
import { SOURCE_URL } from "@/lib/brand";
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
    name: "Events",
    tech: "Transactional outbox · Kafka",
    body: "Events are saved in the same database transaction as the money, then delivered in order: through Kafka, or straight to the notification service on the free live demo. None are lost if delivery fails.",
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
    <div className="mx-auto max-w-6xl px-6 py-16 lg:py-24">
      <PageIntro title="A ledger you can read the source of">
        <p>
          Every feature in the app goes through a documented REST API. Amounts are decimal strings, never
          floating-point numbers, and every request that moves money takes an idempotency key.
        </p>
      </PageIntro>
      <div className="mt-8 flex flex-wrap gap-3">
        <Button asChild size="lg">
          <a href={SOURCE_URL} rel="noreferrer">
            View the source on GitHub
          </a>
        </Button>
        {docs && (
          <Button asChild size="lg" variant="secondary">
            <a href={docs} rel="noreferrer">
              Open the API reference
            </a>
          </Button>
        )}
      </div>

      <section className="mt-24">
        <SectionHeading title="How it fits together" />
        <ul className="mt-10 grid gap-x-12 gap-y-10 sm:grid-cols-2">
          {PARTS.map((part) => (
            <li key={part.name} className="border-t border-rule pt-6">
              <p className="text-lg font-semibold tracking-tight">{part.name}</p>
              <p className="mt-1 font-mono text-xs text-muted">{part.tech}</p>
              <p className="mt-3 leading-relaxed text-ink-soft">{part.body}</p>
            </li>
          ))}
        </ul>
      </section>

      <section className="mt-24 grid gap-12 lg:grid-cols-2 lg:gap-16">
        <div>
          <SectionHeading title="Sending money">
            Send the same idempotency key again and you get the first answer back, not a second payment.
          </SectionHeading>
          <pre className="mt-8 overflow-x-auto rounded-xl bg-night p-5 font-mono text-sm leading-relaxed text-white/85 ring-1 ring-white/10">
            {EXAMPLE}
          </pre>
        </div>
        <div>
          <SectionHeading title="Events">
            Each event carries its id and type in the message headers, so consumers can skip duplicates
            without reading the body.
          </SectionHeading>
          <dl className="mt-8 divide-y divide-rule border-y border-rule">
            {EVENTS.map(([name, meaning]) => (
              <div
                key={name}
                className="grid gap-1 py-3.5 sm:grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)] sm:gap-4"
              >
                <dt className="font-mono text-sm text-ink">{name}</dt>
                <dd className="text-sm text-ink-soft">{meaning}</dd>
              </div>
            ))}
          </dl>
        </div>
      </section>
    </div>
  );
}
