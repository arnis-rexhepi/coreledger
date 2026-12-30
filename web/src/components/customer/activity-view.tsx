"use client";

import { useMemo, useState } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Pagination } from "@/components/pagination";
import { EmptyState, ErrorState, RowsSkeleton } from "@/components/states";
import { useAccounts, useTransactions } from "@/lib/queries";
import { cn } from "@/lib/utils";
import { TransactionList } from "./transaction-list";

/** Every transaction across all of the customer's accounts. */
export function ActivityView() {
  const [page, setPage] = useState(0);
  const accounts = useAccounts();
  const transactions = useTransactions(page, 25);
  const myAccounts = useMemo(
    () => new Map((accounts.data ?? []).map((account) => [account.id, account.name])),
    [accounts.data],
  );

  return (
    <>
      <PageHeader title="Activity" description="All transactions across your accounts." />
      <Panel>
        {transactions.isPending ? (
          <RowsSkeleton rows={10} />
        ) : transactions.isError ? (
          <ErrorState error={transactions.error} onRetry={() => transactions.refetch()} />
        ) : transactions.data.items.length === 0 ? (
          <EmptyState
            title="No activity yet"
            description="Your deposits, transfers and exchanges will show up here."
          />
        ) : (
          <>
            <div className={cn(transactions.isPlaceholderData && "opacity-60")}>
              <TransactionList transactions={transactions.data.items} myAccountIds={myAccounts} />
            </div>
            <Pagination
              page={transactions.data.page}
              totalPages={transactions.data.totalPages}
              totalItems={transactions.data.totalItems}
              onPageChange={(next) => {
                setPage(next);
                window.scrollTo({ top: 0 });
              }}
              busy={transactions.isFetching}
            />
          </>
        )}
      </Panel>
    </>
  );
}
