import { ArrowRight } from "lucide-react";
import type { Metadata } from "next";
import { PageIntro, SectionHeading } from "@/components/site/page-intro";
import { SOURCE_URL } from "@/lib/brand";

export const metadata: Metadata = {
  title: "Security",
  description: "How CoreLedger protects accounts, sessions and the ledger itself.",
};

const FLOW = [
  { where: "Your browser", what: "Holds only a secure cookie that page scripts can't read." },
  { where: "CoreLedger web server", what: "Reads the cookie and adds the short-lived sign-in token." },
  { where: "Ledger API", what: "Checks the token, the role and the input of every request." },
];

const TOPICS = [
  {
    title: "Sessions the browser can't leak",
    body: "Sign-in tokens never reach browser code, so a malicious script on the page has nothing to steal. Tokens are short-lived and renewed in the background, and a renewal token that is used twice signs out the whole session.",
  },
  {
    title: "Two-factor sign-in",
    body: "Customers can add a code from an authenticator app to every sign-in. For bank staff it is required: a staff account can't be used without it.",
  },
  {
    title: "A separate console for staff",
    body: "Staff sign in on their own page, with shorter sessions that end after 15 minutes without activity and after 8 hours at most. Operators can review payments, but only administrators can change accounts.",
  },
  {
    title: "Fraud holds and limits",
    body: "Large amounts and many payments in a short time are held until someone checks them. The money is set aside on a hold account, so it can be released or returned in full. Daily limits apply to every account.",
  },
  {
    title: "An audit trail that can't be edited",
    body: "Every sign-in, payment, review and account change is recorded with who did it and from where. Ledger entries and the audit log are append-only: the database itself rejects changes and deletions.",
  },
  {
    title: "Careful with secrets",
    body: "Passwords are stored with a slow, salted hash and two-factor secrets are encrypted in the database. Repeated sign-in attempts and bursts of payments are rate-limited.",
  },
  {
    title: "Private in the public demo",
    body: "Anyone can enter the demo as a bank operator, so that shared account sees people who signed up themselves only in masked form, and never their IP addresses.",
  },
];

/** Explains, in plain words, how the system keeps accounts and money safe. */
export default function SecurityPage() {
  return (
    <div className="mx-auto max-w-6xl px-6 py-16 lg:py-24">
      <PageIntro title="Built like the money is real">
        <p>
          CoreLedger is a demonstration, but it has the protections a real bank would expect. Here is what
          they are and why they matter.
        </p>
      </PageIntro>

      <ol className="mt-14 grid gap-4 lg:grid-cols-[1fr_auto_1fr_auto_1fr] lg:items-center">
        {FLOW.map((step, index) => (
          <li key={step.where} className="contents">
            {index > 0 && (
              <ArrowRight className="mx-auto size-5 rotate-90 text-faint lg:rotate-0" aria-hidden="true" />
            )}
            <div className="h-full rounded-xl border border-rule bg-surface p-5 shadow-card">
              <p className="font-semibold tracking-tight">{step.where}</p>
              <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{step.what}</p>
            </div>
          </li>
        ))}
      </ol>

      <section className="mt-24">
        <SectionHeading title="What protects your account" />
        <dl className="mt-10 divide-y divide-rule border-y border-rule">
          {TOPICS.map((topic) => (
            <div key={topic.title} className="grid gap-2 py-7 lg:grid-cols-[1fr_2fr] lg:gap-16">
              <dt className="text-lg font-semibold tracking-tight">{topic.title}</dt>
              <dd className="leading-relaxed text-ink-soft">{topic.body}</dd>
            </div>
          ))}
        </dl>
      </section>

      <div className="mt-16 rounded-xl bg-sunken p-6 sm:p-8">
        <p className="font-semibold">Found a security problem?</p>
        <p className="mt-2 max-w-2xl leading-relaxed text-ink-soft">
          Please{" "}
          <a
            href={`${SOURCE_URL}/security/advisories/new`}
            className="font-medium text-brand hover:underline"
          >
            report it privately on GitHub
          </a>{" "}
          instead of opening a public issue. No real money or personal data is held here, but we still want to
          know.
        </p>
      </div>
    </div>
  );
}
