"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { toast } from "sonner";
import { DetailList } from "@/components/layout-parts";
import { AccountNumber, Amount } from "@/components/money";
import { FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter } from "@/components/ui/dialog";
import { Field } from "@/components/ui/field";
import { Textarea } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Transaction } from "@/lib/api/types";
import { formatDateTime, formatMoney } from "@/lib/format";
import { invalidateMoney } from "@/lib/invalidate";
import { partyName } from "@/lib/transactions";

export type Decision = "approve" | "reject";

/** Approve (send on) or reject (return to sender) a payment that was held for review. */
export function ReviewDialog({
  transaction,
  decision,
  onClose,
}: {
  transaction: Transaction | null;
  decision: Decision;
  onClose: () => void;
}) {
  const [note, setNote] = useState("");
  const queryClient = useQueryClient();

  const mutation = useMutation<Transaction, ApiError>({
    mutationFn: () => {
      const params = { path: { transactionId: transaction!.id } };
      const body = { note: note.trim() || undefined };
      return unwrap(
        decision === "approve"
          ? api.POST("/api/v1/admin/reviews/{transactionId}/approve", { params, body })
          : api.POST("/api/v1/admin/reviews/{transactionId}/reject", { params, body }),
      );
    },
    onSuccess: async (result) => {
      await invalidateMoney(queryClient);
      toast.success(decision === "approve" ? "Payment released" : "Payment returned to sender", {
        description: formatMoney(result.amount),
      });
      setNote("");
      onClose();
    },
  });

  const approve = decision === "approve";

  return (
    <Dialog
      open={transaction !== null}
      onOpenChange={(open) => {
        if (!open) {
          setNote("");
          mutation.reset();
          onClose();
        }
      }}
    >
      {transaction && (
        <DialogContent
          title={approve ? "Release this payment?" : "Return this payment?"}
          description={
            approve
              ? "The money moves from the review hold to the recipient."
              : "The money moves from the review hold back to the sender."
          }
        >
          <Amount value={transaction.amount} className="mb-3 block text-2xl font-semibold tracking-tight" />
          <DetailList
            items={[
              {
                label: "From",
                value: (
                  <span className="flex flex-col items-end">
                    {partyName(transaction.source)}
                    {transaction.source.accountNumber && (
                      <AccountNumber
                        value={transaction.source.accountNumber}
                        className="text-xs text-muted"
                      />
                    )}
                  </span>
                ),
              },
              {
                label: "To",
                value: (
                  <span className="flex flex-col items-end">
                    {partyName(transaction.destination)}
                    {transaction.destination.accountNumber && (
                      <AccountNumber
                        value={transaction.destination.accountNumber}
                        className="text-xs text-muted"
                      />
                    )}
                  </span>
                ),
              },
              { label: "Flagged because", value: transaction.flagReason ?? "—" },
              { label: "Created", value: formatDateTime(transaction.createdAt) },
            ]}
          />
          <Field
            label="Note"
            aside={approve ? "Optional" : "Shown to the customer"}
            className="mt-4"
            error={mutation.error?.fieldMessage("note")}
          >
            <Textarea
              value={note}
              onChange={(event) => setNote(event.target.value)}
              maxLength={500}
              placeholder={
                approve
                  ? "e.g. Confirmed with the customer by phone"
                  : "e.g. We couldn't confirm this payment"
              }
            />
          </Field>
          {mutation.error && !mutation.error.fieldMessage("note") && (
            <div className="mt-4">
              <FormError error={mutation.error} />
            </div>
          )}
          <DialogFooter>
            <DialogClose asChild>
              <Button type="button" variant="secondary">
                Not now
              </Button>
            </DialogClose>
            <Button
              variant={approve ? "primary" : "danger"}
              onClick={() => mutation.mutate()}
              loading={mutation.isPending}
            >
              {approve ? "Release payment" : "Return to sender"}
            </Button>
          </DialogFooter>
        </DialogContent>
      )}
    </Dialog>
  );
}
