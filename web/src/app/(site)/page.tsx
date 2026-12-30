import { ArrowLeftRight, FileText, Globe2, ShieldCheck, Timer, UserCheck } from "lucide-react";
import Link from "next/link";
import { Button } from "@/components/ui/button";
import { getSession, homeFor } from "@/lib/server/session";

const FEATURES = [
  {
    icon: ArrowLeftRight,
    title: "Transfers that never half-happen",
    body: "Send to your own accounts or to anyone by account number. Either the whole payment is booked or none of it is.",
  },
  {
    icon: Globe2,
    title: "Euro, dollar and pound accounts",
    body: "Hold several currencies and exchange between them at a quoted rate that is locked when you confirm.",
  },
  {
    icon: Timer,
    title: "Scheduled and repeating payments",
    body: "Pay rent on the first of every month. Payments that come due while the system is down are caught up safely.",
  },
  {
    icon: FileText,
    title: "Statements and receipts",
    body: "PDF and CSV statements for any period up to a year, with a running balance on every line.",
  },
  {
    icon: ShieldCheck,
    title: "Fraud holds and limits",
    body: "Unusually large or fast payments wait for a person to check them. Daily limits apply per account.",
  },
  {
    icon: UserCheck,
    title: "A console for bank staff",
    body: "A separate, two-factor-protected console to review held payments, look up customers and read the audit log.",
  },
];

const PRINCIPLES = [
  {
    title: "Books that always balance",
    body: "Every transaction is written as entries that sum to zero. The database refuses any that don't, and a reconciliation job re-adds everything to prove it.",
  },
  {
    title: "Exactly once, even on retry",
    body: "Each payment carries an idempotency key. Press “Send” twice or lose the connection mid-request: the money still moves only once.",
  },
  {
    title: "Safe with many requests at once",
    body: "Accounts are locked in a fixed order, so hundreds of parallel transfers finish without deadlocks, negative balances or lost updates.",
  },
  {
    title: "Nothing happens unrecorded",
    body: "Sign-ins, payments, freezes and reviews go to an append-only audit log. Events leave through a transactional outbox, so none are lost.",
  },
];

const ENTRIES = [
  { account: "Ana Lopez · Main", side: "Debit", amount: "−7,500.00" },
  { account: "Review hold", side: "Credit", amount: "+7,500.00" },
];

/** The public front page: what CoreLedger is, what it does, and the way in. */
export default async function HomePage() {
  const session = await getSession();
  const signedIn = session.kind === "active";

  return (
    <>
      <section className="mx-auto grid max-w-6xl gap-12 px-6 pt-16 pb-20 lg:grid-cols-[minmax(0,6fr)_minmax(0,5fr)] lg:items-center lg:pt-24">
        <div>
          <p className="text-xs font-medium tracking-[0.14em] text-brand uppercase">Core banking ledger</p>
          <h1 className="mt-4 text-4xl leading-[1.1] font-semibold tracking-tight text-ink sm:text-5xl">
            Money that adds up,
            <br />
            every single time.
          </h1>
          <p className="mt-5 max-w-lg text-base leading-relaxed text-ink-soft">
            CoreLedger keeps accounts, transfers and statements on a double-entry ledger, with the controls a
            bank needs: limits, fraud holds, staff review and a complete audit trail.
          </p>
          <div className="mt-8 flex flex-wrap gap-3">
            {signedIn ? (
              <Button asChild size="lg">
                <Link href={homeFor(session.user.role)}>Open the app</Link>
              </Button>
            ) : (
              <>
                <Button asChild size="lg">
                  <Link href="/demo">Try the live demo</Link>
                </Button>
                <Button asChild size="lg" variant="secondary">
                  <Link href="/register">Open an account</Link>
                </Button>
              </>
            )}
          </div>
          <p className="mt-4 text-xs text-muted">A demonstration system. All money is simulated.</p>
        </div>

        <figure className="rounded-lg border border-rule bg-canvas p-5 shadow-card">
          <figcaption className="flex items-center justify-between text-xs text-muted">
            <span>Transfer held for review</span>
            <span className="rounded-sm bg-warning-soft px-1.5 py-px font-medium text-warning">
              Large amount
            </span>
          </figcaption>
          <table className="mt-4 w-full text-[0.8125rem]">
            <thead>
              <tr className="border-b border-rule text-left text-[0.6875rem] tracking-wide text-muted uppercase">
                <th className="pb-2 font-medium">Account</th>
                <th className="pb-2 font-medium">Side</th>
                <th className="pb-2 text-right font-medium">EUR</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-rule">
              {ENTRIES.map((entry) => (
                <tr key={entry.account}>
                  <td className="py-2.5">{entry.account}</td>
                  <td className="py-2.5 text-muted">{entry.side}</td>
                  <td className="figures py-2.5 text-right font-mono">{entry.amount}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr className="border-t border-rule-strong">
                <td className="pt-2.5 font-medium" colSpan={2}>
                  Sum
                </td>
                <td className="figures pt-2.5 text-right font-mono font-semibold text-credit">0.00</td>
              </tr>
            </tfoot>
          </table>
          <p className="mt-4 border-t border-rule pt-4 text-xs leading-relaxed text-muted">
            The money leaves Ana&apos;s account but waits on a hold account. When staff release it, a second
            balanced transaction moves it on to the recipient.
          </p>
        </figure>
      </section>

      <section className="border-t border-rule">
        <div className="mx-auto max-w-6xl px-6 py-16 lg:py-20">
          <div className="max-w-xl">
            <h2 className="text-2xl font-semibold tracking-tight">Everything an everyday account needs</h2>
            <p className="mt-3 text-[0.9375rem] leading-relaxed text-ink-soft">
              For customers, a clear view of their money. For the bank, the tools to keep it safe.
            </p>
          </div>
          <ul className="mt-10 grid gap-px overflow-hidden rounded-lg border border-rule bg-rule sm:grid-cols-2 lg:grid-cols-3">
            {FEATURES.map(({ icon: Icon, title, body }) => (
              <li key={title} className="bg-surface p-6">
                <Icon className="size-5 text-brand" aria-hidden="true" />
                <h3 className="mt-4 text-[0.9375rem] font-semibold tracking-tight">{title}</h3>
                <p className="mt-1.5 text-[0.8125rem] leading-relaxed text-ink-soft">{body}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section className="border-t border-rule bg-canvas">
        <div className="mx-auto max-w-6xl px-6 py-16 lg:py-20">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
            <h2 className="text-2xl font-semibold tracking-tight">How it stays correct</h2>
            <Link href="/security" className="text-[0.8125rem] font-medium text-brand hover:underline">
              Read about security →
            </Link>
          </div>
          <ol className="mt-10 grid gap-x-12 gap-y-10 sm:grid-cols-2">
            {PRINCIPLES.map((principle, index) => (
              <li key={principle.title} className="border-t border-rule-strong pt-5">
                <span className="figures font-mono text-xs text-faint">0{index + 1}</span>
                <h3 className="mt-2 text-[0.9375rem] font-semibold tracking-tight">{principle.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-ink-soft">{principle.body}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      <section className="border-t border-rule">
        <div className="mx-auto flex max-w-6xl flex-col items-start gap-6 px-6 py-16 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="text-xl font-semibold tracking-tight">See it from both sides</h2>
            <p className="mt-1.5 text-[0.9375rem] text-ink-soft">
              Sign in as a customer or as a bank operator. No account needed.
            </p>
          </div>
          <Button asChild size="lg">
            <Link href="/demo">Open the live demo</Link>
          </Button>
        </div>
      </section>
    </>
  );
}
