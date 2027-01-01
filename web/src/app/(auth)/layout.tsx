import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/logo";
import { MARK } from "@/lib/brand";
import { cn } from "@/lib/utils";

// A sample account, so the panel shows what the app looks like once you're in.
const ACTIVITY = [
  { label: "Salary · Northwind Design", amount: "+€3,450.00", incoming: true },
  { label: "Ben Carter · Dinner on Friday", amount: "−€42.50", incoming: false },
  { label: "Exchanged EUR to USD", amount: "−€100.00", incoming: false },
];

/** Two-column layout for sign-in and sign-up: a cobalt brand panel on the left, the form on the right. */
export default function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="grid min-h-dvh lg:grid-cols-[minmax(0,5fr)_minmax(0,6fr)]">
      <aside className="relative isolate hidden flex-col justify-between overflow-hidden bg-cobalt p-10 text-white lg:flex xl:p-14">
        {/* The logo's ring, drawn large as a quiet background shape. */}
        <svg
          viewBox="0 0 24 24"
          className="absolute -right-48 -bottom-48 -z-10 size-[40rem] text-white/10"
          aria-hidden="true"
        >
          <path
            d={MARK.ring}
            fill="none"
            stroke="currentColor"
            strokeWidth={MARK.ringWidth}
            strokeLinecap="round"
          />
          <circle cx="12" cy="12" r={MARK.dotRadius} fill="currentColor" />
        </svg>

        <Link href="/" className="w-fit">
          <Logo tone="brand" />
        </Link>

        <div className="max-w-md">
          <p className="text-4xl leading-[1.08] font-semibold tracking-[-0.03em] text-balance">
            Money that adds up, every single time.
          </p>
          <figure className="mt-10 rounded-xl bg-surface p-5 text-ink shadow-pop" aria-hidden="true">
            <figcaption className="flex items-center justify-between text-sm text-muted">
              <span>Main account</span>
              <span className="text-xs font-medium">EUR</span>
            </figcaption>
            <p className="figures mt-1 text-3xl font-semibold tracking-tight">€10,921.32</p>
            <ul className="mt-5 divide-y divide-rule border-t border-rule">
              {ACTIVITY.map((line) => (
                <li key={line.label} className="flex items-center justify-between gap-4 py-2.5 text-sm">
                  <span className="truncate text-ink-soft">{line.label}</span>
                  <span className={cn("figures font-medium", line.incoming ? "text-credit" : "text-ink")}>
                    {line.amount}
                  </span>
                </li>
              ))}
            </ul>
          </figure>
        </div>

        <p className="text-sm text-white/70">Demo system. All money is simulated.</p>
      </aside>

      <main className="flex flex-col bg-surface">
        <div className="flex h-16 items-center px-6 lg:hidden">
          <Link href="/">
            <Logo />
          </Link>
        </div>
        <div className="flex flex-1 items-center justify-center px-6 py-12">
          <div className="w-full max-w-sm">{children}</div>
        </div>
      </main>
    </div>
  );
}
