"use client";

import { ArrowUpRight, CalendarClock, Wallet } from "lucide-react";
import Link from "next/link";
import { useMemo } from "react";
import { useSessionUser } from "@/components/app/session-context";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Amount } from "@/components/money";
import { EmptyState, ErrorState, Notice, RowsSkeleton } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { formatDate, humanize } from "@/lib/format";
import { sumAmounts } from "@/lib/money";
import { useAccounts, useBalanceHistory, useScheduledTransfers, useTransactions } from "@/lib/queries";
import type { Account } from "@/lib/api/types";
import { AccountCard } from "./account-card";
import { OpenAccountDialog } from "./open-account-dialog";
import { BalanceChart } from "./balance-chart";
import { TransactionList } from "./transaction-list";

function greeting(hour: number) {
  if (hour < 12) return "Good morning";
  if (hour < 18) return "Good afternoon";
  return "Good evening";
}

/** The last 30 days of one account, drawn small beside the totals. */
function BalanceTrend({ account }: { account: Account }) {
  const history = useBalanceHistory(account.id, 30);
  return (
    <figure className="min-w-0">
      {history.isPending ? (
        <Skeleton className="h-32" />
      ) : history.isError ? null : (
        <BalanceChart points={history.data} compact />
      )}
      <figcaption className="mt-2 text-sm text-muted">{account.name} · last 30 days</figcaption>
    </figure>
  );
}

/** The customer's home page: totals, accounts, recent activity and upcoming payments. */
export function DashboardView() {
  const user = useSessionUser();
  const accounts = useAccounts();
  const transactions = useTransactions(0, 8);
  const scheduled = useScheduledTransfers();

  const myAccounts = useMemo(
    () => new Map((accounts.data ?? []).map((account) => [account.id, account.name])),
    [accounts.data],
  );

  // Totals per currency. Different currencies are never added together.
  const totals = useMemo(() => {
    const byCurrency = new Map<string, string[]>();
    for (const account of accounts.data ?? []) {
      if (account.status === "CLOSED") continue;
      byCurrency.set(account.currency, [...(byCurrency.get(account.currency) ?? []), account.balance.amount]);
    }
    return [...byCurrency].map(([currency, amounts]) => ({ currency, amount: sumAmounts(amounts) }));
  }, [accounts.data]);

  const upcoming = (scheduled.data ?? [])
    .filter((schedule) => schedule.status === "ACTIVE" && schedule.nextRunDate)
    .sort((a, b) => (a.nextRunDate ?? "").localeCompare(b.nextRunDate ?? ""))
    .slice(0, 4);

  const held = (transactions.data?.items ?? []).filter((item) => item.status === "PENDING_REVIEW");
  const heldOutgoing = held.filter((item) => item.source.accountId && myAccounts.has(item.source.accountId));
  const heldIncoming = held.length - heldOutgoing.length;
  const firstName = user.name.split(" ")[0] ?? user.name;
  // The first open account sets the headline currency; other currencies are listed under it.
  const mainAccount = accounts.data?.find((account) => account.status !== "CLOSED");
  const [mainTotal, ...otherTotals] = [...totals].sort(
    (a, b) => Number(b.currency === mainAccount?.currency) - Number(a.currency === mainAccount?.currency),
  );

  return (
    <>
      <PageHeader
        title={`${greeting(new Date().getHours())}, ${firstName}`}
        actions={
          <>
            <OpenAccountDialog />
            <Button asChild>
              <Link href="/send">
                <ArrowUpRight />
                Send money
              </Link>
            </Button>
          </>
        }
      />

      {heldOutgoing.length > 0 && (
        <Notice tone="warning" title="We're checking a payment you sent" className="mb-6">
          {heldOutgoing.length === 1 ? "One payment is" : `${heldOutgoing.length} payments are`} on hold for a
          routine check. The money is set aside and will be sent, or returned to you, shortly.
        </Notice>
      )}
      {heldIncoming > 0 && (
        <Notice title="A payment to you is being checked" className="mb-6">
          It will reach your account as soon as the bank&apos;s routine check is complete.
        </Notice>
      )}

      <section aria-labelledby="balances" className="mb-8">
        <h2 id="balances" className="sr-only">
          Balances
        </h2>
        {accounts.isPending ? (
          <>
            <Skeleton className="mb-4 h-56 rounded-xl" />
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
              {[0, 1, 2].map((index) => (
                <Skeleton key={index} className="h-40 rounded-xl" />
              ))}
            </div>
          </>
        ) : accounts.isError ? (
          <Panel>
            <ErrorState error={accounts.error} onRetry={() => accounts.refetch()} />
          </Panel>
        ) : accounts.data.length === 0 ? (
          <Panel>
            <EmptyState
              icon={<Wallet />}
              title="You don't have an account yet"
              description="Open one to start receiving and sending money."
              action={<OpenAccountDialog variant="primary" />}
            />
          </Panel>
        ) : (
          <>
            {mainTotal && mainAccount && (
              <div className="mb-4 grid items-end gap-8 rounded-xl border border-rule bg-surface p-6 shadow-card sm:p-8 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
                <dl>
                  <dt className="text-sm text-muted">Total in {mainTotal.currency}</dt>
                  <dd className="mt-2">
                    <Amount
                      value={mainTotal}
                      className="text-4xl leading-none font-semibold tracking-[-0.03em] sm:text-5xl"
                    />
                  </dd>
                  {otherTotals.map((total) => (
                    <dd key={total.currency} className="mt-3 text-sm text-muted">
                      and <Amount value={total} className="font-medium text-ink" /> in {total.currency}
                    </dd>
                  ))}
                </dl>
                <BalanceTrend account={mainAccount} />
              </div>
            )}
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
              {accounts.data.map((account) => (
                <AccountCard key={account.id} account={account} />
              ))}
            </div>
          </>
        )}
      </section>

      <div className="grid gap-6 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <Panel
          title="Recent activity"
          actions={
            <Button asChild variant="ghost" size="sm">
              <Link href="/activity">View all</Link>
            </Button>
          }
        >
          {transactions.isPending ? (
            <RowsSkeleton rows={6} />
          ) : transactions.isError ? (
            <ErrorState error={transactions.error} onRetry={() => transactions.refetch()} />
          ) : transactions.data.items.length === 0 ? (
            <EmptyState
              title="No activity yet"
              description="Deposits, transfers and exchanges will appear here."
            />
          ) : (
            <TransactionList transactions={transactions.data.items} myAccountIds={myAccounts} />
          )}
        </Panel>

        <Panel
          title="Upcoming payments"
          actions={
            <Button asChild variant="ghost" size="sm">
              <Link href="/scheduled">Manage</Link>
            </Button>
          }
        >
          {scheduled.isPending ? (
            <RowsSkeleton rows={3} />
          ) : scheduled.isError ? (
            <ErrorState error={scheduled.error} onRetry={() => scheduled.refetch()} />
          ) : upcoming.length === 0 ? (
            <EmptyState
              icon={<CalendarClock />}
              title="Nothing scheduled"
              description="Set up a standing order for rent or savings."
            />
          ) : (
            <ul className="divide-y divide-rule">
              {upcoming.map((schedule) => (
                <li key={schedule.id} className="flex items-center justify-between gap-3 px-5 py-3.5">
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium">
                      {schedule.destinationHolderName ?? schedule.description ?? "Scheduled transfer"}
                    </p>
                    <p className="text-sm text-muted">
                      {formatDate(schedule.nextRunDate!)} · {humanize(schedule.frequency)}
                    </p>
                  </div>
                  <Amount value={schedule.amount} className="text-sm font-medium" />
                </li>
              ))}
            </ul>
          )}
        </Panel>
      </div>
    </>
  );
}
