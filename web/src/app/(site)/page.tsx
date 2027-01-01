import { Check } from "lucide-react";
import Link from "next/link";
import accountDark from "@/assets/product/account-dark.png";
import accountLight from "@/assets/product/account-light.png";
import dashboardDark from "@/assets/product/dashboard-dark.png";
import dashboardLight from "@/assets/product/dashboard-light.png";
import sendDark from "@/assets/product/send-dark.png";
import sendLight from "@/assets/product/send-light.png";
import staffDark from "@/assets/product/staff-dark.png";
import staffLight from "@/assets/product/staff-light.png";
import { DemoPeople } from "@/components/site/demo-people";
import { SectionHeading } from "@/components/site/page-intro";
import { ProductShot, type Shot } from "@/components/site/product-shot";
import { Button } from "@/components/ui/button";
import { getSession, homeFor } from "@/lib/server/session";

const FACTS = [
  {
    title: "Books that always balance",
    body: "Every payment is written as entries that sum to zero, and the database refuses any that don't.",
  },
  {
    title: "Exactly once",
    body: "Press send twice or lose the connection halfway: the money still moves only once.",
  },
  {
    title: "Safe under load",
    body: "Hundreds of payments at the same moment finish without wrong balances or deadlocks.",
  },
  {
    title: "Nothing unrecorded",
    body: "Sign-ins, payments and staff actions go to an audit log that can't be edited.",
  },
];

const FEATURES: { title: string; body: string; points: string[]; shot: Shot; alt: string }[] = [
  {
    title: "Move money without second-guessing",
    body: "Pay anyone by account number and see who you're paying before you confirm. A payment is booked whole or not at all.",
    points: [
      "Accounts in euro, dollar, pound and Swiss franc",
      "Exchange at a rate that's locked when you confirm",
      "Scheduled payments, pay-me links and test-card top-ups",
    ],
    shot: { light: sendLight, dark: sendDark },
    alt: "The Send money form, showing the recipient's name before the payment is confirmed",
  },
  {
    title: "Every cent accounted for",
    body: "Each account shows its balance over time and a running balance on every line, so you can always see how you got here.",
    points: [
      "PDF and CSV statements for any period up to a year",
      "A receipt for every payment",
      "A notification whenever money arrives or leaves",
    ],
    shot: { light: accountLight, dark: accountDark },
    alt: "An account page with a balance chart and the list of transactions",
  },
  {
    title: "A console for the people who keep it safe",
    body: "Large or unusual payments wait for a person. Staff check them in a separate console with its own two-factor sign-in.",
    points: [
      "Release or return held payments",
      "Look up customers and freeze accounts",
      "An audit log and a one-click reconciliation",
    ],
    shot: { light: staffLight, dark: staffDark },
    alt: "The staff console, with key figures, money held per currency and a passing reconciliation",
  },
];

const ENTRIES = [
  { account: "Ana Lopez · Main", side: "Debit", amount: "−7,500.00" },
  { account: "Review hold", side: "Credit", amount: "+7,500.00" },
];

/** The public front page: what CoreLedger is, what it does, and the way in. */
export default async function HomePage() {
  const session = await getSession();

  return (
    <>
      <section className="mx-auto max-w-6xl px-6 pt-16 lg:pt-24">
        <div className="max-w-3xl">
          <h1 className="text-5xl leading-[1.02] font-semibold tracking-[-0.035em] text-balance text-ink sm:text-6xl lg:text-7xl">
            Money that adds up, every single time.
          </h1>
          <p className="mt-6 max-w-xl text-lg leading-relaxed text-ink-soft">
            CoreLedger runs accounts, payments and statements on a double-entry ledger, with the controls a
            bank needs: limits, fraud holds, staff review and a complete audit trail.
          </p>
          <div className="mt-9 flex flex-wrap gap-3">
            {session.kind === "active" ? (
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
          <p className="mt-4 text-sm text-muted">A demonstration bank. All money is simulated.</p>
        </div>

        <div className="relative isolate mt-14 lg:mt-16">
          <div
            className="absolute inset-x-[10%] -top-12 bottom-1/3 -z-10 rounded-full bg-brand/15 blur-3xl"
            aria-hidden="true"
          />
          <ProductShot
            shot={{ light: dashboardLight, dark: dashboardDark }}
            alt="A customer's overview in CoreLedger: total balance with a trend line, accounts, recent activity and upcoming payments"
            address="coreledger.vercel.app"
            sizes="(min-width: 1200px) 1104px, 100vw"
            eager
            className="[mask-image:linear-gradient(to_bottom,black_65%,transparent)]"
          />
        </div>
      </section>

      <section className="mx-auto max-w-6xl px-6 pt-8 pb-24">
        <dl className="grid gap-x-10 gap-y-8 border-t border-rule pt-10 sm:grid-cols-2 lg:grid-cols-4">
          {FACTS.map((fact) => (
            <div key={fact.title}>
              <dt className="font-semibold tracking-tight text-ink">{fact.title}</dt>
              <dd className="mt-2 text-sm leading-relaxed text-ink-soft">{fact.body}</dd>
            </div>
          ))}
        </dl>
      </section>

      <section id="product" className="mx-auto max-w-6xl scroll-mt-16 space-y-24 px-6 pb-28 lg:space-y-32">
        {FEATURES.map((feature, index) => (
          <div key={feature.title} className="grid items-center gap-10 lg:grid-cols-2 lg:gap-16">
            <div className={index % 2 === 1 ? "lg:order-last" : undefined}>
              <SectionHeading title={feature.title}>{feature.body}</SectionHeading>
              <ul className="mt-6 space-y-3">
                {feature.points.map((point) => (
                  <li key={point} className="flex gap-3 text-ink-soft">
                    <Check className="mt-1 size-4 shrink-0 text-brand" aria-hidden="true" />
                    {point}
                  </li>
                ))}
              </ul>
            </div>
            <div className="aspect-[5/4] overflow-hidden rounded-xl bg-sunken pt-8 pl-8 sm:pt-12 sm:pl-12">
              <ProductShot
                shot={feature.shot}
                alt={feature.alt}
                sizes="(min-width: 1024px) 720px, 130vw"
                className="w-[140%] max-w-none rounded-none rounded-tl-lg border-r-0 border-b-0"
              />
            </div>
          </div>
        ))}
      </section>

      <section className="border-t border-rule">
        <div className="mx-auto grid max-w-6xl items-center gap-12 px-6 py-24 lg:grid-cols-2 lg:gap-16">
          <div>
            <SectionHeading title="Double-entry, enforced by the database">
              Money never just appears in an account. It always comes from somewhere, so every transaction is
              two or more entries that add up to zero. Balances are worked out from those entries, and a
              reconciliation adds everything up again to prove nothing went missing.
            </SectionHeading>
            <Link href="/security" className="mt-6 inline-block font-medium text-brand hover:underline">
              How CoreLedger stays correct →
            </Link>
          </div>

          <figure className="rounded-xl border border-rule bg-surface p-6 shadow-card">
            <figcaption className="flex items-center justify-between text-sm text-muted">
              <span>A €7,500 payment, held for review</span>
              <span className="rounded-sm bg-warning-soft px-1.5 py-px text-xs font-medium text-warning">
                Large amount
              </span>
            </figcaption>
            <table className="mt-5 w-full text-sm">
              <thead>
                <tr className="border-b border-rule text-left text-xs text-muted">
                  <th className="pb-2 font-medium">Account</th>
                  <th className="pb-2 font-medium">Side</th>
                  <th className="pb-2 text-right font-medium">EUR</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-rule">
                {ENTRIES.map((entry) => (
                  <tr key={entry.account}>
                    <td className="py-3">{entry.account}</td>
                    <td className="py-3 text-muted">{entry.side}</td>
                    <td className="figures py-3 text-right font-mono">{entry.amount}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr className="border-t border-rule-strong">
                  <td className="pt-3 font-medium" colSpan={2}>
                    Sum
                  </td>
                  <td className="figures pt-3 text-right font-mono font-semibold text-credit">0.00</td>
                </tr>
              </tfoot>
            </table>
            <p className="mt-5 border-t border-rule pt-4 text-sm leading-relaxed text-muted">
              The money leaves Ana&apos;s account but waits on a hold account. When staff release it, a second
              balanced transaction moves it on to the recipient.
            </p>
          </figure>
        </div>
      </section>

      <section className="bg-sunken">
        <div className="mx-auto max-w-6xl px-6 py-24">
          <SectionHeading title="Try it from both sides">
            Sign in as a customer or as a bank operator. No account needed, and none of it is real money.
          </SectionHeading>
          <div className="mt-12">
            <DemoPeople />
          </div>
        </div>
      </section>
    </>
  );
}
