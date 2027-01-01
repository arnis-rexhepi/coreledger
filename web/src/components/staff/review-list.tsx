"use client";

import { ArrowRight, ShieldAlert } from "lucide-react";
import { useState } from "react";
import { AccountNumber, Amount } from "@/components/money";
import { Button } from "@/components/ui/button";
import type { Party, Transaction } from "@/lib/api/types";
import { formatDateTime, formatRelative, humanize } from "@/lib/format";
import { partyName } from "@/lib/transactions";
import { cn } from "@/lib/utils";
import { ReviewDialog, type Decision } from "./review-dialog";

function PartyLine({ label, party }: { label: string; party: Party }) {
  return (
    <div className="min-w-0">
      <p className="text-xs text-muted">{label}</p>
      <p className="truncate font-medium">{partyName(party)}</p>
      {party.accountNumber && <AccountNumber value={party.accountNumber} className="text-xs text-muted" />}
    </div>
  );
}

/**
 * Held payments as cards: why the rules stopped each one, who it is between, and the two
 * decisions a reviewer can make.
 */
export function ReviewList({
  transactions,
  dimmed = false,
}: {
  transactions: Transaction[];
  dimmed?: boolean;
}) {
  const [selected, setSelected] = useState<{ transaction: Transaction; decision: Decision } | null>(null);

  return (
    <>
      <ul className={cn("divide-y divide-rule", dimmed && "opacity-60")}>
        {transactions.map((transaction) => (
          <li
            key={transaction.id}
            className="grid gap-5 p-5 lg:grid-cols-[minmax(0,1fr)_auto] lg:items-center"
          >
            <div className="min-w-0 space-y-4">
              {transaction.flagReason && (
                <p className="flex items-start gap-2 text-sm font-medium text-warning">
                  <ShieldAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                  {transaction.flagReason}
                </p>
              )}
              <div className="grid items-center gap-4 sm:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)]">
                <PartyLine label="From" party={transaction.source} />
                <ArrowRight className="hidden size-4 text-faint sm:block" aria-hidden="true" />
                <PartyLine label="To" party={transaction.destination} />
              </div>
              {transaction.description && (
                <p className="truncate text-sm text-ink-soft">“{transaction.description}”</p>
              )}
            </div>

            <div className="flex flex-wrap items-end justify-between gap-4 lg:flex-col lg:items-end">
              <div className="lg:text-right">
                <Amount value={transaction.amount} className="text-2xl font-semibold tracking-tight" />
                <p className="text-sm text-muted" title={formatDateTime(transaction.createdAt)}>
                  {humanize(transaction.type)} · held {formatRelative(transaction.createdAt)}
                </p>
              </div>
              <div className="flex gap-2">
                <Button
                  variant="danger-outline"
                  onClick={() => setSelected({ transaction, decision: "reject" })}
                >
                  Return
                </Button>
                <Button onClick={() => setSelected({ transaction, decision: "approve" })}>Release</Button>
              </div>
            </div>
          </li>
        ))}
      </ul>
      <ReviewDialog
        transaction={selected?.transaction ?? null}
        decision={selected?.decision ?? "approve"}
        onClose={() => setSelected(null)}
      />
    </>
  );
}
