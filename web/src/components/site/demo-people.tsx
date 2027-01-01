import { Check } from "lucide-react";
import { DemoAccessButton } from "@/components/site/demo-access";
import { initials } from "@/lib/format";
import { serverEnv } from "@/lib/server/env";
import { cn } from "@/lib/utils";

const PEOPLE = [
  {
    who: "customer" as const,
    role: "Customer",
    name: "Ana Lopez",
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

/** The two demo people, each with what to try and a button that signs the visitor in as them. */
export function DemoPeople() {
  const demo = serverEnv().demo;
  const available = { customer: Boolean(demo.customer), staff: Boolean(demo.staff) };

  return (
    <div className="grid gap-6 md:grid-cols-2">
      {PEOPLE.map((person) => (
        <section
          key={person.who}
          className="flex flex-col rounded-xl border border-rule bg-surface p-6 shadow-card"
        >
          <div className="flex items-center gap-3">
            <span
              className={cn(
                "flex size-10 items-center justify-center rounded-full text-xs font-semibold",
                person.who === "staff" ? "bg-ink text-surface" : "bg-brand-soft text-brand",
              )}
              aria-hidden="true"
            >
              {initials(person.name)}
            </span>
            <div>
              <h3 className="font-semibold tracking-tight">{person.name}</h3>
              <p className="text-xs text-muted">{person.role}</p>
            </div>
          </div>
          <p className="mt-4 text-sm text-ink-soft">{person.lead}</p>
          <ul className="mt-5 flex-1 space-y-2.5">
            {person.tryList.map((item) => (
              <li key={item} className="flex gap-2.5 text-sm text-ink-soft">
                <Check className="mt-0.5 size-4 shrink-0 text-brand" aria-hidden="true" />
                {item}
              </li>
            ))}
          </ul>
          <div className="mt-6">
            {available[person.who] ? (
              <DemoAccessButton who={person.who} label={person.button} />
            ) : (
              <p className="rounded-md bg-sunken px-3 py-2.5 text-sm text-muted">
                Demo access isn&apos;t switched on for this installation.
              </p>
            )}
          </div>
        </section>
      ))}
    </div>
  );
}
