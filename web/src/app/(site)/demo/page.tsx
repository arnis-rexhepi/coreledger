import { Check } from "lucide-react";
import type { Metadata } from "next";
import Link from "next/link";
import { DemoAccessButton } from "@/components/site/demo-access";
import { serverEnv } from "@/lib/server/env";

export const metadata: Metadata = {
  title: "Live demo",
  description: "Try CoreLedger as a customer or as bank staff, with simulated money.",
};

const PEOPLE = [
  {
    who: "customer" as const,
    role: "Customer",
    name: "Ana Lopez",
    initials: "AL",
    lead: "A customer with euro and dollar accounts and a few months of history.",
    tryList: [
      "Send money to Ben Carter, or to anyone by account number",
      "Exchange euros to dollars at a live quote",
      "Send more than €5,000 and watch it go on hold for review",
      "Download a PDF statement or a receipt",
    ],
    button: "Enter as Ana",
  },
  {
    who: "staff" as const,
    role: "Bank operator",
    name: "Riley Morgan",
    initials: "RM",
    lead: "An operator in the staff console. Two-factor sign-in is done for you in the demo.",
    tryList: [
      "Release or return payments in the review queue",
      "Look up customers and their accounts",
      "Read the audit log of every sign-in and payment",
      "Run a reconciliation to prove the books balance",
    ],
    button: "Enter as Riley",
  },
];

/** Explains the demo and lets visitors in as one of two demo people. */
export default function DemoPage() {
  const demo = serverEnv().demo;
  const available = { customer: Boolean(demo.customer), staff: Boolean(demo.staff) };

  return (
    <div className="mx-auto max-w-5xl px-6 py-16 lg:py-20">
      <div className="max-w-2xl">
        <p className="text-xs font-medium tracking-[0.14em] text-brand uppercase">Live demo</p>
        <h1 className="mt-3 text-3xl font-semibold tracking-tight sm:text-4xl">See both sides of the bank</h1>
        <p className="mt-4 text-base leading-relaxed text-ink-soft">
          Step in as a customer, or as the staff member who reviews their payments. Everything is real
          software running on simulated money, and the demo data is put back regularly.
        </p>
      </div>

      <div className="mt-12 grid gap-6 md:grid-cols-2">
        {PEOPLE.map((person) => (
          <section
            key={person.who}
            className="flex flex-col rounded-xl border border-rule bg-surface p-6 shadow-card"
          >
            <div className="flex items-center gap-3">
              <span
                className={
                  person.who === "staff"
                    ? "flex size-10 items-center justify-center rounded-full bg-ink text-xs font-semibold text-surface"
                    : "flex size-10 items-center justify-center rounded-full bg-brand-soft text-xs font-semibold text-brand"
                }
                aria-hidden="true"
              >
                {person.initials}
              </span>
              <div>
                <h2 className="text-[0.9375rem] font-semibold tracking-tight">{person.name}</h2>
                <p className="text-xs text-muted">{person.role}</p>
              </div>
            </div>
            <p className="mt-4 text-sm text-ink-soft">{person.lead}</p>
            <ul className="mt-5 flex-1 space-y-2.5">
              {person.tryList.map((item) => (
                <li key={item} className="flex gap-2.5 text-[0.8125rem] text-ink-soft">
                  <Check className="mt-0.5 size-4 shrink-0 text-brand" aria-hidden="true" />
                  {item}
                </li>
              ))}
            </ul>
            <div className="mt-6">
              {available[person.who] ? (
                <DemoAccessButton who={person.who} label={person.button} />
              ) : (
                <p className="rounded-md bg-sunken px-3 py-2.5 text-[0.8125rem] text-muted">
                  Demo access isn&apos;t switched on for this installation.
                </p>
              )}
            </div>
          </section>
        ))}
      </div>

      <p className="mt-10 text-[0.8125rem] text-muted">
        Prefer your own account?{" "}
        <Link href="/register" className="font-medium text-brand hover:underline">
          Open one in a minute
        </Link>
        . New accounts come with play money, so you can send, exchange and request money straight away.
      </p>
    </div>
  );
}
