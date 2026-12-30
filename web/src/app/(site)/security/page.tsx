import { Fingerprint, KeyRound, Lock, ScrollText, ShieldAlert, Timer } from "lucide-react";
import type { Metadata } from "next";
import { PageIntro } from "@/components/site/page-intro";

export const metadata: Metadata = {
  title: "Security",
  description: "How CoreLedger protects accounts, sessions and the ledger itself.",
};

const SECTIONS = [
  {
    icon: Lock,
    title: "Sessions the browser can't leak",
    body: "Your sign-in token lives in a secure, httpOnly cookie that page scripts can't read. The web app talks to the ledger from its own server, so tokens never pass through browser code. Tokens are short-lived and renewed in the background; a reused renewal token signs out the whole session.",
  },
  {
    icon: Fingerprint,
    title: "Two-factor sign-in",
    body: "Customers can add a code from an authenticator app to every sign-in. For bank staff it is required: a staff account can't be used without it.",
  },
  {
    icon: Timer,
    title: "A separate console for staff",
    body: "Staff sign in on their own page, with their own shorter sessions: they end after 15 minutes without activity and after 8 hours at most. Operators can review payments but only administrators can change accounts.",
  },
  {
    icon: ShieldAlert,
    title: "Fraud holds and limits",
    body: "Large amounts and many payments in a short time are held until someone checks them. The money is set aside on a hold account, so it can be released or returned in full.",
  },
  {
    icon: ScrollText,
    title: "An audit trail that can't be edited",
    body: "Every sign-in, payment, review and account change is recorded with who did it and from where. Ledger entries and the audit log are append-only: the database itself rejects changes and deletions.",
  },
  {
    icon: KeyRound,
    title: "Careful with secrets",
    body: "Passwords are stored with a slow, salted hash. Two-factor secrets are encrypted in the database. Repeated sign-in attempts and bursts of payments are rate-limited.",
  },
];

/** Explains, in plain words, how the system keeps accounts and money safe. */
export default function SecurityPage() {
  return (
    <div className="mx-auto max-w-6xl px-6 py-16 lg:py-20">
      <PageIntro eyebrow="Security" title="Built like the money is real">
        <p>
          CoreLedger is a demonstration, but it is built with the protections a real bank would expect. Here
          is what they are and why they matter.
        </p>
      </PageIntro>
      <ul className="mt-12 grid gap-x-12 gap-y-10 md:grid-cols-2">
        {SECTIONS.map(({ icon: Icon, title, body }) => (
          <li key={title} className="flex gap-4">
            <span className="flex size-9 shrink-0 items-center justify-center rounded-md bg-brand-soft text-brand">
              <Icon className="size-4" aria-hidden="true" />
            </span>
            <div>
              <h2 className="text-[0.9375rem] font-semibold tracking-tight">{title}</h2>
              <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{body}</p>
            </div>
          </li>
        ))}
      </ul>
      <div className="mt-16 rounded-lg border border-rule bg-canvas p-6 text-sm text-ink-soft">
        <p className="font-medium text-ink">Found a security problem?</p>
        <p className="mt-1">
          Please report it privately through the project&apos;s repository instead of opening a public issue.
          No real money or personal data is held here, but we still want to know.
        </p>
      </div>
    </div>
  );
}
