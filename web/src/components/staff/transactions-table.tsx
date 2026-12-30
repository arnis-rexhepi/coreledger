"use client";

import { ArrowRight } from "lucide-react";
import type { ReactNode } from "react";
import { AccountNumber, Amount } from "@/components/money";
import { TransactionStatusBadge } from "@/components/status";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import type { Party, Transaction } from "@/lib/api/types";
import { formatDate, formatTime, humanize } from "@/lib/format";
import { partyName } from "@/lib/transactions";
import { cn } from "@/lib/utils";

function PartyCell({ party }: { party: Party }) {
  return (
    <span className="block min-w-0">
      <span className="block truncate">{partyName(party)}</span>
      {party.accountNumber && <AccountNumber value={party.accountNumber} className="text-xs text-muted" />}
    </span>
  );
}

/** Staff view of transactions: both sides, amount, status and why it was flagged. */
export function TransactionsTable({
  transactions,
  dimmed = false,
  actions,
}: {
  transactions: Transaction[];
  dimmed?: boolean;
  actions?: (transaction: Transaction) => ReactNode;
}) {
  return (
    <Table>
      <THead>
        <TR>
          <TH>Created</TH>
          <TH>From</TH>
          <TH aria-hidden="true" className="w-4 px-0" />
          <TH>To</TH>
          <TH className="hidden lg:table-cell">Type</TH>
          <TH className="text-right">Amount</TH>
          <TH>Status</TH>
          {actions && (
            <TH>
              <span className="sr-only">Actions</span>
            </TH>
          )}
        </TR>
      </THead>
      <TBody className={cn(dimmed && "opacity-60")}>
        {transactions.map((transaction) => (
          <TR key={transaction.id} className="align-top">
            <TD className="whitespace-nowrap">
              <span className="block">{formatDate(transaction.createdAt)}</span>
              <span className="text-xs text-muted">{formatTime(transaction.createdAt)}</span>
            </TD>
            <TD className="max-w-48">
              <PartyCell party={transaction.source} />
            </TD>
            <TD className="w-4 px-0 text-faint">
              <ArrowRight className="size-3.5" aria-hidden="true" />
            </TD>
            <TD className="max-w-48">
              <PartyCell party={transaction.destination} />
            </TD>
            <TD className="hidden text-muted lg:table-cell">{humanize(transaction.type)}</TD>
            <TD className="text-right">
              <Amount value={transaction.amount} className="font-medium" />
              {transaction.counterAmount && (
                <span className="block text-xs text-muted">
                  → <Amount value={transaction.counterAmount} />
                </span>
              )}
            </TD>
            <TD>
              <TransactionStatusBadge status={transaction.status} />
              {transaction.flagReason && (
                <span className="mt-1 block max-w-56 min-w-44 text-xs text-muted">
                  {transaction.flagReason}
                </span>
              )}
            </TD>
            {actions && <TD className="text-right whitespace-nowrap">{actions(transaction)}</TD>}
          </TR>
        ))}
      </TBody>
    </Table>
  );
}
