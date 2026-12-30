"use client";

import { ArrowDownToLine, ArrowUpFromLine, ArrowUpRight, Check, Copy, FileText, Search } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { toast } from "sonner";
import { DetailList, PageHeader, Panel, Stat } from "@/components/layout-parts";
import { AccountNumber, Amount } from "@/components/money";
import { Pagination } from "@/components/pagination";
import { EmptyState, ErrorState, Notice, RowsSkeleton } from "@/components/states";
import { AccountStatusBadge, TransactionStatusBadge } from "@/components/status";
import { Button } from "@/components/ui/button";
import { Input, Select } from "@/components/ui/input";
import { Segmented } from "@/components/ui/segmented";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import { ApiError } from "@/lib/api/errors";
import type { Account, TransactionType } from "@/lib/api/types";
import { formatAccountNumber, formatDate, formatTime, humanize } from "@/lib/format";
import { useAccount, useAccounts, useActivity, useBalanceHistory, type ActivityFilters } from "@/lib/queries";
import { partyName } from "@/lib/transactions";
import { cn } from "@/lib/utils";
import { BalanceChart } from "./balance-chart";
import { CashDialog } from "./cash-dialog";
import { TransactionDialog } from "./transaction-dialog";

function CopyNumber({ value }: { value: string }) {
  const [copied, setCopied] = useState(false);
  return (
    <button
      type="button"
      className="inline-flex cursor-pointer items-center gap-1.5 rounded-sm text-muted transition-colors hover:text-ink"
      onClick={async () => {
        await navigator.clipboard.writeText(value);
        setCopied(true);
        setTimeout(() => setCopied(false), 1500);
      }}
      aria-label={`Copy account number ${formatAccountNumber(value)}`}
    >
      <AccountNumber value={value} />
      {copied ? <Check className="size-3.5 text-credit" /> : <Copy className="size-3.5" />}
    </button>
  );
}

const DIRECTIONS = [
  { value: "ALL", label: "All" },
  { value: "IN", label: "Money in" },
  { value: "OUT", label: "Money out" },
] as const;

const TYPES: { value: TransactionType | ""; label: string }[] = [
  { value: "", label: "All types" },
  { value: "TRANSFER", label: "Transfers" },
  { value: "EXCHANGE", label: "Exchanges" },
  { value: "DEPOSIT", label: "Deposits" },
  { value: "WITHDRAWAL", label: "Withdrawals" },
];

/** Search box and filters above the activity list. Typing waits a moment before searching. */
function ActivityFilterBar({
  value,
  onChange,
}: {
  value: ActivityFilters;
  onChange: (next: ActivityFilters) => void;
}) {
  const [text, setText] = useState(value.q ?? "");
  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (text.trim() !== (value.q ?? "")) onChange({ ...value, q: text.trim() });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [text, value, onChange]);

  return (
    <div className="flex flex-col gap-2 border-b border-rule px-5 py-3 sm:flex-row sm:items-center">
      <div className="relative flex-1">
        <Search
          className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-faint"
          aria-hidden="true"
        />
        <Input
          type="search"
          value={text}
          onChange={(event) => setText(event.target.value)}
          placeholder="Search by name or reference"
          aria-label="Search activity"
          className="h-8 pl-9 text-[0.8125rem]"
          maxLength={100}
        />
      </div>
      <div className="flex gap-2">
        <Segmented
          label="Direction"
          value={value.direction ?? "ALL"}
          onChange={(direction) => onChange({ ...value, direction })}
          options={[...DIRECTIONS]}
        />
        <Select
          aria-label="Type"
          value={value.type ?? ""}
          onChange={(event) =>
            onChange({ ...value, type: (event.target.value || undefined) as TransactionType | undefined })
          }
          className="h-8 w-auto text-[0.8125rem]"
        >
          {TYPES.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </Select>
      </div>
    </div>
  );
}

function ActivityTable({ account }: { account: Account }) {
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<ActivityFilters>({});
  const [openId, setOpenId] = useState<string | null>(null);
  const activity = useActivity(account.id, page, 20, filters);
  const mine = new Map([[account.id, account.name]]);
  const filtered = Boolean(filters.q || filters.type || (filters.direction && filters.direction !== "ALL"));
  const changeFilters = useCallback((next: ActivityFilters) => {
    setFilters(next);
    setPage(0);
  }, []);

  const bar = <ActivityFilterBar value={filters} onChange={changeFilters} />;
  if (activity.isPending)
    return (
      <>
        {bar}
        <RowsSkeleton rows={8} />
      </>
    );
  if (activity.isError)
    return (
      <>
        {bar}
        <ErrorState error={activity.error} onRetry={() => activity.refetch()} />
      </>
    );
  if (activity.data.items.length === 0) {
    return (
      <>
        {bar}
        {filtered ? (
          <EmptyState
            title="Nothing matches"
            description="Try another name or reference, or clear the filters."
            action={
              <Button variant="secondary" size="sm" onClick={() => changeFilters({})}>
                Clear filters
              </Button>
            }
          />
        ) : (
          <EmptyState
            title="No transactions yet"
            description="Money in and out of this account will be listed here."
          />
        )}
      </>
    );
  }

  return (
    <>
      {bar}
      <Table>
        <THead>
          <TR>
            <TH>Date</TH>
            <TH>Details</TH>
            <TH className="hidden md:table-cell">Type</TH>
            <TH className="text-right">Amount</TH>
            <TH className="hidden text-right sm:table-cell">Balance</TH>
          </TR>
        </THead>
        <TBody className={cn(activity.isPlaceholderData && "opacity-60")}>
          {activity.data.items.map((row) => (
            <TR
              key={row.entryId}
              className="cursor-pointer hover:bg-sunken/60"
              onClick={() => setOpenId(row.transactionId)}
            >
              <TD className="whitespace-nowrap text-muted">
                <span className="block text-ink">{formatDate(row.createdAt)}</span>
                <span className="text-xs">{formatTime(row.createdAt)}</span>
              </TD>
              <TD className="w-full max-w-0">
                <span className="flex items-center gap-2">
                  <span className="truncate font-medium">{partyName(row.counterparty)}</span>
                  {row.status !== "COMPLETED" && <TransactionStatusBadge status={row.status} />}
                </span>
                {row.description && (
                  <span className="block truncate text-xs text-muted">{row.description}</span>
                )}
              </TD>
              <TD className="hidden text-muted md:table-cell">{humanize(row.type)}</TD>
              <TD className="text-right">
                <Amount value={row.amount} signed className="font-medium" />
              </TD>
              <TD className="hidden text-right text-muted sm:table-cell">
                <Amount value={row.balanceAfter} />
              </TD>
            </TR>
          ))}
        </TBody>
      </Table>
      <Pagination
        page={activity.data.page}
        totalPages={activity.data.totalPages}
        totalItems={activity.data.totalItems}
        onPageChange={setPage}
        busy={activity.isFetching}
      />
      <TransactionDialog transactionId={openId} myAccountIds={mine} onClose={() => setOpenId(null)} />
    </>
  );
}

function HistoryPanel({ account }: { account: Account }) {
  const [days, setDays] = useState<"30" | "90">("30");
  const history = useBalanceHistory(account.id, Number(days));
  return (
    <Panel
      title="Balance"
      description="End-of-day balance"
      actions={
        <Segmented
          label="Period"
          value={days}
          onChange={setDays}
          options={[
            { value: "30", label: "30 days" },
            { value: "90", label: "90 days" },
          ]}
        />
      }
      bodyClassName="px-3 pt-4 pb-2"
    >
      {history.isPending ? (
        <Skeleton className="mx-2 mb-2 h-52" />
      ) : history.isError ? (
        <ErrorState error={history.error} onRetry={() => history.refetch()} />
      ) : (
        <BalanceChart points={history.data} />
      )}
    </Panel>
  );
}

/** One account: balance, chart, actions and the full statement of entries. */
/** Stripe sends customers here with ?top-up=cancelled when they leave its page without paying. */
function useCancelledTopUpNotice() {
  const searchParams = useSearchParams();
  const router = useRouter();
  const pathname = usePathname();
  const cancelled = searchParams.get("top-up") === "cancelled";
  useEffect(() => {
    if (!cancelled) return;
    toast("Card payment cancelled", { description: "Nothing was charged and your balance hasn't changed." });
    router.replace(pathname as `/accounts/${string}`, { scroll: false });
  }, [cancelled, pathname, router]);
}

export function AccountView({ id }: { id: string }) {
  const account = useAccount(id);
  const accounts = useAccounts();
  useCancelledTopUpNotice();

  if (account.isPending) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-16 w-72" />
        <Skeleton className="h-28 w-full rounded-lg" />
        <Skeleton className="h-64 w-full rounded-lg" />
      </div>
    );
  }
  if (account.isError) {
    const notFound = account.error instanceof ApiError && account.error.status === 404;
    return (
      <Panel>
        {notFound ? (
          <EmptyState
            title="Account not found"
            description="It may have been closed, or the link is wrong."
            action={
              <Button asChild variant="secondary">
                <Link href="/dashboard">Back to overview</Link>
              </Button>
            }
          />
        ) : (
          <ErrorState error={account.error} onRetry={() => account.refetch()} />
        )}
      </Panel>
    );
  }

  const data = account.data;
  const active = data.status === "ACTIVE";
  const otherCount = (accounts.data ?? []).filter((item) => item.id !== data.id).length;

  return (
    <>
      <PageHeader
        eyebrow={
          <Link href="/dashboard" className="hover:text-ink">
            Overview
          </Link>
        }
        title={
          <span className="flex items-center gap-3">
            {data.name}
            <AccountStatusBadge status={data.status} />
          </span>
        }
        description={<CopyNumber value={data.accountNumber} />}
        actions={
          <>
            <CashDialog
              kind="deposit"
              account={data}
              trigger={
                <Button variant="secondary" disabled={!active}>
                  <ArrowDownToLine />
                  Add money
                </Button>
              }
            />
            <CashDialog
              kind="withdrawal"
              account={data}
              trigger={
                <Button variant="secondary" disabled={!active}>
                  <ArrowUpFromLine />
                  Withdraw
                </Button>
              }
            />
            <Button asChild variant="secondary">
              <Link href={`/statements?account=${data.id}`}>
                <FileText />
                Statement
              </Link>
            </Button>
            {active && (
              <Button asChild>
                <Link href={`/send?from=${data.id}`}>
                  <ArrowUpRight />
                  Send
                </Link>
              </Button>
            )}
          </>
        }
      />

      {data.status === "FROZEN" && (
        <Notice tone="warning" title="This account is frozen" className="mb-6">
          You can still receive money, but you can&apos;t send or withdraw from it.
          {data.statusReason && <> Reason given: {data.statusReason}</>} Contact support if you think this is
          a mistake.
        </Notice>
      )}
      {data.status === "CLOSED" && (
        <Notice title="This account is closed" className="mb-6">
          Its history stays available for your records.
        </Notice>
      )}

      <div className="mb-6 grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,2fr)]">
        <Panel bodyClassName="p-5">
          <dl className="grid grid-cols-2 gap-5 lg:grid-cols-1">
            <Stat label="Balance" value={<Amount value={data.balance} />} />
            <Stat
              label="Available to send today"
              value={<Amount value={data.availableToday} />}
              hint={
                <>
                  Daily limit <Amount value={data.dailyLimit} />
                </>
              }
            />
          </dl>
          <div className="mt-5 border-t border-rule pt-3">
            <DetailList
              items={[
                { label: "Currency", value: data.currency },
                { label: "Opened", value: formatDate(data.createdAt) },
                { label: "Other accounts", value: otherCount },
              ]}
            />
          </div>
        </Panel>
        <HistoryPanel account={data} />
      </div>

      <Panel title="Transactions">
        <ActivityTable account={data} />
      </Panel>
    </>
  );
}
