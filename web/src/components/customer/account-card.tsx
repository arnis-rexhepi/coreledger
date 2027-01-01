import { ArrowRight } from "lucide-react";
import Link from "next/link";
import { AccountNumber, Amount } from "@/components/money";
import { AccountStatusBadge } from "@/components/status";
import type { Account } from "@/lib/api/types";
import { currencySymbol } from "@/lib/format";
import { cn } from "@/lib/utils";

/** One account on the overview: name, number, balance and how much can still be sent today. */
export function AccountCard({ account }: { account: Account }) {
  const inactive = account.status !== "ACTIVE";
  return (
    <Link
      href={`/accounts/${account.id}`}
      className="group flex flex-col rounded-xl border border-rule bg-surface p-5 shadow-card transition-colors hover:border-rule-strong focus-visible:border-brand"
    >
      <div className="flex items-center gap-3">
        <span
          className={cn(
            "flex size-10 shrink-0 items-center justify-center rounded-full text-sm font-semibold",
            inactive ? "bg-sunken text-muted" : "bg-brand-soft text-brand",
          )}
          aria-hidden="true"
        >
          {currencySymbol(account.currency)}
        </span>
        <div className="min-w-0">
          <p className="truncate font-medium text-ink">{account.name}</p>
          <AccountNumber value={account.accountNumber} className="text-xs text-muted" />
        </div>
      </div>
      <Amount
        value={account.balance}
        className={cn("mt-6 text-2xl leading-none font-semibold tracking-tight", inactive && "text-muted")}
      />
      <div className="mt-3 flex items-center justify-between gap-3 text-sm text-muted">
        {inactive ? (
          <AccountStatusBadge status={account.status} />
        ) : (
          <span>
            <Amount value={account.availableToday} /> available today
          </span>
        )}
        <ArrowRight
          className="size-4 text-faint transition-colors group-hover:text-brand"
          aria-hidden="true"
        />
      </div>
    </Link>
  );
}
