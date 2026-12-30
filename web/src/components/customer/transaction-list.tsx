"use client";

import { ArrowDownLeft, ArrowLeftRight, ArrowUpRight } from "lucide-react";
import { useMemo, useState } from "react";
import { Amount } from "@/components/money";
import { TransactionStatusBadge } from "@/components/status";
import type { Transaction } from "@/lib/api/types";
import { formatDayLabel, formatTime } from "@/lib/format";
import { describeTransaction, type MyAccounts } from "@/lib/transactions";
import { cn } from "@/lib/utils";
import { TransactionDialog } from "./transaction-dialog";

const ICONS = { in: ArrowDownLeft, out: ArrowUpRight, between: ArrowLeftRight };

/** Transactions grouped by day, newest first. Clicking a row opens its details. */
export function TransactionList({
  transactions,
  myAccountIds,
  groupByDay = true,
}: {
  transactions: Transaction[];
  myAccountIds: MyAccounts;
  groupByDay?: boolean;
}) {
  const [openId, setOpenId] = useState<string | null>(null);

  const groups = useMemo(() => {
    const result: { label: string; items: Transaction[] }[] = [];
    for (const transaction of transactions) {
      const label = groupByDay ? formatDayLabel(transaction.createdAt) : "";
      const last = result.at(-1);
      if (last && last.label === label) last.items.push(transaction);
      else result.push({ label, items: [transaction] });
    }
    return result;
  }, [transactions, groupByDay]);

  return (
    <>
      <div>
        {groups.map((group, groupIndex) => (
          <div key={`${group.label}-${groupIndex}`}>
            {groupByDay && (
              <div className="sticky top-14 z-10 border-b border-rule bg-sunken/80 px-5 py-1.5 text-[0.6875rem] font-medium tracking-wide text-muted uppercase backdrop-blur lg:top-0">
                {group.label}
              </div>
            )}
            <ul className="divide-y divide-rule">
              {group.items.map((transaction) => {
                const view = describeTransaction(transaction, myAccountIds);
                const Icon = ICONS[view.direction];
                const rejected = transaction.status === "REJECTED";
                // Held or returned payments aren't money the customer has, so they're never shown in green.
                const settled = transaction.status === "COMPLETED";
                return (
                  <li key={transaction.id}>
                    <button
                      type="button"
                      onClick={() => setOpenId(transaction.id)}
                      className="flex w-full cursor-pointer items-center gap-3.5 px-5 py-3 text-left transition-colors hover:bg-sunken/60 focus-visible:bg-sunken/60 focus-visible:outline-none"
                    >
                      <span
                        className={cn(
                          "flex size-8 shrink-0 items-center justify-center rounded-full border",
                          view.direction === "in"
                            ? "border-brand/15 bg-brand-soft text-credit"
                            : "border-rule bg-sunken text-ink-soft",
                        )}
                        aria-hidden="true"
                      >
                        <Icon className="size-3.5" />
                      </span>
                      <span className="min-w-0 flex-1">
                        <span className="flex items-center gap-2">
                          <span className="truncate text-[0.8125rem] font-medium text-ink">{view.title}</span>
                          {transaction.status !== "COMPLETED" && (
                            <TransactionStatusBadge status={transaction.status} />
                          )}
                        </span>
                        <span className="block truncate text-xs text-muted">
                          {view.subtitle} · {formatTime(transaction.createdAt)}
                        </span>
                      </span>
                      <span className="text-right">
                        <Amount
                          value={view.signed}
                          // A move between your own accounts changes no total, so it gets no plus or minus.
                          signed={view.direction !== "between" || Boolean(view.received)}
                          className={cn(
                            "block text-[0.8125rem] font-medium",
                            !settled && "text-muted",
                            rejected && "text-faint line-through",
                          )}
                        />
                        {view.received && (
                          <Amount value={view.received} signed className="block text-xs text-muted" />
                        )}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          </div>
        ))}
      </div>
      <TransactionDialog transactionId={openId} myAccountIds={myAccountIds} onClose={() => setOpenId(null)} />
    </>
  );
}
