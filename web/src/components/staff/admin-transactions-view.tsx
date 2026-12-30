"use client";

import { useState } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Pagination } from "@/components/pagination";
import { EmptyState, ErrorState, RowsSkeleton } from "@/components/states";
import { Segmented } from "@/components/ui/segmented";
import type { TransactionStatus } from "@/lib/api/types";
import { useAdminTransactions } from "@/lib/queries";
import { TransactionsTable } from "./transactions-table";

type Filter = TransactionStatus | "ALL";

/** Every transaction in the bank, newest first, filterable by status. */
export function AdminTransactionsView() {
  const [status, setStatus] = useState<Filter>("ALL");
  const [page, setPage] = useState(0);
  const transactions = useAdminTransactions(status, page);

  return (
    <>
      <PageHeader
        title="Transactions"
        description="All money movements across the bank."
        actions={
          <Segmented
            label="Status"
            value={status}
            onChange={(next) => {
              setStatus(next);
              setPage(0);
            }}
            options={[
              { value: "ALL", label: "All" },
              { value: "COMPLETED", label: "Completed" },
              { value: "PENDING_REVIEW", label: "In review" },
              { value: "REJECTED", label: "Returned" },
            ]}
          />
        }
      />
      <Panel>
        {transactions.isPending ? (
          <RowsSkeleton rows={10} />
        ) : transactions.isError ? (
          <ErrorState error={transactions.error} onRetry={() => transactions.refetch()} />
        ) : transactions.data.items.length === 0 ? (
          <EmptyState title="No transactions" description="Nothing matches this filter yet." />
        ) : (
          <>
            <TransactionsTable
              transactions={transactions.data.items}
              dimmed={transactions.isPlaceholderData}
            />
            <Pagination
              page={transactions.data.page}
              totalPages={transactions.data.totalPages}
              totalItems={transactions.data.totalItems}
              onPageChange={setPage}
              busy={transactions.isFetching}
            />
          </>
        )}
      </Panel>
    </>
  );
}
