import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/logo";

// A worked example of double entry, shown beside the sign-in form.
const POSTING = [
  { account: "Ana Lopez · Main account", amount: "−42.50" },
  { account: "Ben Carter · Main account", amount: "+42.50" },
];

/** Two-column layout for sign-in and sign-up: the form on the right, a quiet brand panel on the left. */
export default function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="grid min-h-dvh lg:grid-cols-[minmax(0,5fr)_minmax(0,6fr)]">
      <aside className="relative hidden flex-col justify-between overflow-hidden bg-night p-10 text-white lg:flex">
        <Link href="/" className="w-fit [&_span]:text-white">
          <Logo />
        </Link>

        <div className="max-w-sm">
          <p className="text-[0.6875rem] font-medium tracking-[0.14em] text-white/45 uppercase">
            Journal entry
          </p>
          <div className="mt-4 rounded-lg border border-white/10 bg-white/[0.03]">
            <div className="flex items-center justify-between border-b border-white/10 px-4 py-3 text-xs text-white/55">
              <span>Transfer</span>
              <span className="font-mono">EUR</span>
            </div>
            {POSTING.map((line) => (
              <div
                key={line.account}
                className="flex items-center justify-between border-b border-white/10 px-4 py-3 text-[0.8125rem]"
              >
                <span className="text-white/80">{line.account}</span>
                <span className="figures font-mono text-white">{line.amount}</span>
              </div>
            ))}
            <div className="flex items-center justify-between px-4 py-3 text-[0.8125rem]">
              <span className="text-white/45">Sum of entries</span>
              <span className="figures font-mono text-mint">0.00</span>
            </div>
          </div>
          <p className="mt-6 text-sm leading-relaxed text-white/60">
            Every movement of money is written as entries that add up to zero. Balances are derived from them,
            so the books can always be checked.
          </p>
        </div>

        <p className="text-xs text-white/35">Demo system. All money is simulated.</p>
      </aside>

      <main className="flex flex-col bg-surface">
        <div className="flex h-16 items-center px-6 lg:hidden">
          <Link href="/">
            <Logo />
          </Link>
        </div>
        <div className="flex flex-1 items-center justify-center px-6 py-10">
          <div className="w-full max-w-[22rem]">{children}</div>
        </div>
      </main>
    </div>
  );
}
