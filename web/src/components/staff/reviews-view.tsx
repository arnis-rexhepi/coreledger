"use client";

import { ShieldCheck } from "lucide-react";
import { useState } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Pagination } from "@/components/pagination";
import { EmptyState, ErrorState, RowsSkeleton } from "@/components/states";
import { Button } from "@/components/ui/button";
import type { Transaction } from "@/lib/api/types";
import { useReviewQueue } from "@/lib/queries";
import { ReviewDialog, type Decision } from "./review-dialog";
import { TransactionsTable } from "./transactions-table";

/** Payments the fraud rules held back, oldest first, waiting for a person to decide. */
export function ReviewsView() {
  const [page, setPage] = useState(0);
  const reviews = useReviewQueue(page);
  const [selected, setSelected] = useState<{ transaction: Transaction; decision: Decision } | null>(null);

  return (
    <>
      <PageHeader
        title="Review queue"
        description="Payments held by the fraud rules. Release them to the recipient or return them to the sender."
      />
      <Panel>
        {reviews.isPending ? (
          <RowsSkeleton rows={5} />
        ) : reviews.isError ? (
          <ErrorState error={reviews.error} onRetry={() => reviews.refetch()} />
        ) : reviews.data.items.length === 0 ? (
          <EmptyState
            icon={<ShieldCheck />}
            title="Nothing to review"
            description="Held payments appear here when a rule flags them, for example a large amount or many payments in a short time."
          />
        ) : (
          <>
            <TransactionsTable
              transactions={reviews.data.items}
              dimmed={reviews.isPlaceholderData}
              actions={(transaction) => (
                <div className="flex justify-end gap-1.5">
                  <Button
                    size="sm"
                    variant="danger-outline"
                    onClick={() => setSelected({ transaction, decision: "reject" })}
                  >
                    Return
                  </Button>
                  <Button size="sm" onClick={() => setSelected({ transaction, decision: "approve" })}>
                    Release
                  </Button>
                </div>
              )}
            />
            <Pagination
              page={reviews.data.page}
              totalPages={reviews.data.totalPages}
              totalItems={reviews.data.totalItems}
              onPageChange={setPage}
              busy={reviews.isFetching}
            />
          </>
        )}
      </Panel>
      <ReviewDialog
        transaction={selected?.transaction ?? null}
        decision={selected?.decision ?? "approve"}
        onClose={() => setSelected(null)}
      />
    </>
  );
}
