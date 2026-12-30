"use client";

import Link from "next/link";
import type { ReactNode } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Amount } from "@/components/money";
import { EmptyState, ErrorState, RowsSkeleton } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useAdminOverview, useReviewQueue } from "@/lib/queries";
import { cn } from "@/lib/utils";
import { ReconciliationVerdict, RunReconciliationButton } from "./reconciliation-summary";
import { TransactionsTable } from "./transactions-table";

function Tile({
  label,
  value,
  href,
  attention = false,
}: {
  label: string;
  value: ReactNode;
  href?: string;
  attention?: boolean;
}) {
  const body = (
    <>
      <p className="text-xs text-muted">{label}</p>
      <p className={cn("figures mt-1.5 text-2xl font-semibold tracking-tight", attention && "text-warning")}>
        {value}
      </p>
    </>
  );
  // On phones the grid has two columns, so the odd last tile takes the whole row instead of leaving a gap.
  const className = "block bg-surface px-5 py-4 last:col-span-2 md:last:col-span-1";
  return href ? (
    <Link href={href as never} className={cn(className, "transition-colors hover:bg-sunken/60")}>
      {body}
    </Link>
  ) : (
    <div className={className}>{body}</div>
  );
}

/** The staff landing page: the state of the bank at a glance. */
export function OverviewView() {
  const overview = useAdminOverview({ refetchInterval: 15_000 });
  const reviews = useReviewQueue(0);

  return (
    <>
      <PageHeader title="Operations" description="Live figures from the ledger." />

      {overview.isPending ? (
        <Skeleton className="mb-6 h-24 rounded-lg" />
      ) : overview.isError ? (
        <Panel className="mb-6">
          <ErrorState error={overview.error} onRetry={() => overview.refetch()} />
        </Panel>
      ) : (
        <>
          <div className="mb-6 grid grid-cols-2 gap-px overflow-hidden rounded-lg border border-rule bg-rule shadow-card md:grid-cols-5">
            <Tile
              label="Customers"
              value={overview.data.customers.toLocaleString("en-US")}
              href="/staff/customers"
            />
            <Tile label="Customer accounts" value={overview.data.customerAccounts.toLocaleString("en-US")} />
            <Tile
              label="Waiting for review"
              value={overview.data.pendingReviews}
              href="/staff/reviews"
              attention={overview.data.pendingReviews > 0}
            />
            <Tile
              label="Events not yet sent"
              value={overview.data.unpublishedEvents}
              href="/staff/events"
              attention={overview.data.unpublishedEvents > 50}
            />
            <Tile label="Active schedules" value={overview.data.activeSchedules} />
          </div>

          <div className="mb-6 grid gap-6 lg:grid-cols-2">
            <Panel title="Customer money held" description="What the bank owes its customers, per currency">
              {overview.data.customerDeposits.length === 0 ? (
                <EmptyState title="No deposits yet" />
              ) : (
                <ul className="divide-y divide-rule">
                  {overview.data.customerDeposits.map((money) => (
                    <li key={money.currency} className="flex items-center justify-between px-5 py-3">
                      <span className="font-mono text-xs text-muted">{money.currency}</span>
                      <Amount value={money} className="text-[0.9375rem] font-semibold" />
                    </li>
                  ))}
                </ul>
              )}
            </Panel>
            <Panel
              title="Reconciliation"
              description="Checks that every currency's entries add up to zero"
              actions={<RunReconciliationButton />}
              bodyClassName="p-5"
            >
              <ReconciliationVerdict report={overview.data.lastReconciliation} />
              <Button asChild variant="link" size="sm" className="mt-3">
                <Link href="/staff/reconciliation">See all runs</Link>
              </Button>
            </Panel>
          </div>
        </>
      )}

      <Panel
        title="Waiting for review"
        actions={
          <Button asChild variant="ghost" size="sm">
            <Link href="/staff/reviews">Open queue</Link>
          </Button>
        }
      >
        {reviews.isPending ? (
          <RowsSkeleton rows={3} />
        ) : reviews.isError ? (
          <ErrorState error={reviews.error} onRetry={() => reviews.refetch()} />
        ) : reviews.data.items.length === 0 ? (
          <EmptyState
            title="Nothing waiting"
            description="Payments flagged by the fraud rules will appear here."
          />
        ) : (
          <TransactionsTable transactions={reviews.data.items.slice(0, 5)} />
        )}
      </Panel>
    </>
  );
}
