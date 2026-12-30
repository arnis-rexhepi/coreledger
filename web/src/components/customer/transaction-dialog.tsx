"use client";

import { Download } from "lucide-react";
import { DetailList } from "@/components/layout-parts";
import { AccountNumber, Amount } from "@/components/money";
import { ErrorState } from "@/components/states";
import { TransactionStatusBadge } from "@/components/status";
import { Dialog, DialogContent } from "@/components/ui/dialog";
import { Skeleton } from "@/components/ui/skeleton";
import type { Party } from "@/lib/api/types";
import { formatDateTime, humanize } from "@/lib/format";
import { useTransaction } from "@/lib/queries";
import { describeTransaction, partyName, type MyAccounts } from "@/lib/transactions";
import { Button } from "@/components/ui/button";

function PartyValue({ party }: { party: Party }) {
  return (
    <span className="flex flex-col items-end">
      <span>{partyName(party)}</span>
      {party.accountNumber && <AccountNumber value={party.accountNumber} className="text-xs text-muted" />}
    </span>
  );
}

/** Full details of one transaction, loaded when the dialog opens. */
export function TransactionDialog({
  transactionId,
  myAccountIds,
  onClose,
}: {
  transactionId: string | null;
  myAccountIds: MyAccounts;
  onClose: () => void;
}) {
  const query = useTransaction(transactionId);
  const transaction = query.data;

  return (
    <Dialog open={transactionId !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent title="Transaction details" size="md">
        {query.isPending && (
          <div className="space-y-3">
            <Skeleton className="h-8 w-40" />
            <Skeleton className="h-4 w-full" />
            <Skeleton className="h-4 w-full" />
            <Skeleton className="h-4 w-2/3" />
          </div>
        )}
        {query.isError && <ErrorState error={query.error} onRetry={() => query.refetch()} className="py-4" />}
        {transaction && (
          <>
            <div className="mb-5 flex items-start justify-between gap-4">
              <div>
                <p className="text-xs text-muted">{humanize(transaction.type)}</p>
                <Amount
                  value={describeTransaction(transaction, myAccountIds).signed}
                  signed
                  className="mt-0.5 block text-2xl font-semibold tracking-tight"
                />
                {transaction.counterAmount && (
                  <p className="mt-0.5 text-[0.8125rem] text-muted">
                    Received <Amount value={transaction.counterAmount} /> at {transaction.exchangeRate}
                  </p>
                )}
              </div>
              <TransactionStatusBadge status={transaction.status} />
            </div>
            {transaction.status === "PENDING_REVIEW" && (
              <p className="mb-4 rounded-md bg-warning-soft px-3 py-2.5 text-[0.8125rem] text-ink-soft">
                This payment is on hold for a routine check. The money is set aside and will be sent, or
                returned to you, once the check is done.
              </p>
            )}
            {transaction.status === "REJECTED" && (
              <p className="mb-4 rounded-md bg-danger-soft px-3 py-2.5 text-[0.8125rem] text-ink-soft">
                This payment was not sent. The money was returned to your account.
                {transaction.reviewNote && <> Note from the bank: “{transaction.reviewNote}”</>}
              </p>
            )}
            <DetailList
              items={[
                { label: "From", value: <PartyValue party={transaction.source} /> },
                { label: "To", value: <PartyValue party={transaction.destination} /> },
                ...(transaction.description ? [{ label: "Reference", value: transaction.description }] : []),
                { label: "Created", value: formatDateTime(transaction.createdAt) },
                ...(transaction.completedAt
                  ? [{ label: "Completed", value: formatDateTime(transaction.completedAt) }]
                  : []),
                {
                  label: "Transaction ID",
                  value: <span className="font-mono text-xs break-all">{transaction.id}</span>,
                },
              ]}
            />
            {transaction.status === "COMPLETED" && (
              <div className="mt-5 flex justify-end border-t border-rule pt-4">
                <Button variant="secondary" size="sm" asChild>
                  {/* A plain link: the browser downloads the PDF through the app's own API route. */}
                  <a href={`/api/v1/transactions/${transaction.id}/receipt`} download>
                    <Download />
                    Download receipt
                  </a>
                </Button>
              </div>
            )}
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}
