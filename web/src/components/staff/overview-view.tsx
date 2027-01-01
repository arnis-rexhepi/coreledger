"use client";

import type { Route } from "next";
import { ArrowRight } from "lucide-react";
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
import { ReviewList } from "./review-list";
import { formatCount } from "@/lib/format";

/** One key figure. It turns amber when it needs someone's attention. */
function Figure({
  label,
  value,
  hint,
  href,
  attention = false,
}: {
  label: string;
  value: ReactNode;
  hint: ReactNode;
  href?: Route;
  attention?: boolean;
}) {
  const body = (
    <>
      <p className="flex items-center justify-between gap-2 text-sm text-muted">
        {label}
        {href && <ArrowRight className="size-4 text-faint" aria-hidden="true" />}
      </p>
      <p className={cn("figures mt-3 text-3xl font-semibold tracking-tight", attention && "text-warning")}>
        {value}
      </p>
      <p className="mt-1 text-sm text-muted">{hint}</p>
    </>
  );
  const className = cn(
    "block rounded-xl border bg-surface p-5 shadow-card",
    attention ? "border-warning/40" : "border-rule",
  );
  return href ? (
    <Link href={href} className={cn(className, "transition-colors hover:border-rule-strong")}>
      {body}
    </Link>
  ) : (
    <div className={className}>{body}</div>
  );
}

/** The staff landing page: the state of the bank at a glance, and what needs a decision. */
export function OverviewView() {
  const overview = useAdminOverview({ refetchInterval: 15_000 });
  const reviews = useReviewQueue(0);

  return (
    <>
      <PageHeader title="Operations" description="Live figures from the ledger." />

      {overview.isPending ? (
        <div className="mb-8 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {[0, 1, 2, 3].map((index) => (
            <Skeleton key={index} className="h-36 rounded-xl" />
          ))}
        </div>
      ) : overview.isError ? (
        <Panel className="mb-8">
          <ErrorState error={overview.error} onRetry={() => overview.refetch()} />
        </Panel>
      ) : (
        <>
          <div className="mb-8 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Figure
              label="Waiting for review"
              value={overview.data.pendingReviews}
              hint={overview.data.pendingReviews > 0 ? "Payments on hold" : "Nothing on hold"}
              href="/staff/reviews"
              attention={overview.data.pendingReviews > 0}
            />
            <Figure
              label="Customers"
              value={formatCount(overview.data.customers)}
              hint={`${formatCount(overview.data.customerAccounts)} accounts`}
              href="/staff/customers"
            />
            <Figure
              label="Events waiting to send"
              value={formatCount(overview.data.unpublishedEvents)}
              hint="In the outbox"
              href="/staff/events"
              attention={overview.data.unpublishedEvents > 50}
            />
            <Figure
              label="Active schedules"
              value={formatCount(overview.data.activeSchedules)}
              hint="Standing orders"
            />
          </div>

          <div className="mb-8 grid gap-6 lg:grid-cols-2">
            <Panel title="Customer money held" description="What the bank owes its customers, per currency">
              {overview.data.customerDeposits.length === 0 ? (
                <EmptyState title="No deposits yet" />
              ) : (
                <ul className="divide-y divide-rule">
                  {overview.data.customerDeposits.map((money) => (
                    <li key={money.currency} className="flex items-center justify-between px-5 py-3.5">
                      <span className="text-sm text-muted">{money.currency}</span>
                      <Amount value={money} className="text-lg font-semibold tracking-tight" />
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
        title="Needs a decision"
        description="The oldest held payments first"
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
          <ReviewList transactions={reviews.data.items.slice(0, 3)} />
        )}
      </Panel>
    </>
  );
}
