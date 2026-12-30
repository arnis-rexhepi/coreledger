import Link from "next/link";
import { AccountNumber, Amount } from "@/components/money";
import { AccountStatusBadge } from "@/components/status";
import type { Account } from "@/lib/api/types";
import { cn } from "@/lib/utils";

/** One account on the overview: name, number, balance and how much can still be sent today. */
export function AccountCard({ account }: { account: Account }) {
  const inactive = account.status !== "ACTIVE";
  return (
    <Link
      href={`/accounts/${account.id}`}
      className="group flex flex-col rounded-lg border border-rule bg-surface p-5 shadow-card transition-colors hover:border-rule-strong focus-visible:border-brand"
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="truncate text-[0.8125rem] font-medium text-ink">{account.name}</p>
          <AccountNumber value={account.accountNumber} className="text-xs text-muted" />
        </div>
        <span className="font-mono text-[0.6875rem] font-medium text-faint">{account.currency}</span>
      </div>
      <Amount
        value={account.balance}
        className={cn(
          "mt-6 text-[1.625rem] leading-none font-semibold tracking-tight",
          inactive && "text-muted",
        )}
      />
      <div className="mt-3 flex items-center justify-between gap-3 text-xs text-muted">
        {inactive ? (
          <AccountStatusBadge status={account.status} />
        ) : (
          <span>
            <Amount value={account.availableToday} /> available today
          </span>
        )}
        <span className="text-faint transition-colors group-hover:text-brand" aria-hidden="true">
          →
        </span>
      </div>
    </Link>
  );
}
