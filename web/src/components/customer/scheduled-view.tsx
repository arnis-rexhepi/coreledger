"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { CalendarClock } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { PageHeader, Panel } from "@/components/layout-parts";
import { AccountNumber, Amount } from "@/components/money";
import { EmptyState, ErrorState, RowsSkeleton } from "@/components/states";
import { ScheduleStatusBadge } from "@/components/status";
import { Button } from "@/components/ui/button";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { ScheduledTransfer } from "@/lib/api/types";
import { formatDate, formatMoney, humanize } from "@/lib/format";
import { keys, useAccounts, useScheduledTransfers } from "@/lib/queries";
import { ScheduleDialog } from "./schedule-dialog";

const FREQUENCY_LABEL = { ONCE: "One-off", DAILY: "Daily", WEEKLY: "Weekly", MONTHLY: "Monthly" } as const;

/** Standing orders and future-dated payments, with a way to cancel them. */
export function ScheduledView() {
  const schedules = useScheduledTransfers();
  const accounts = useAccounts();
  const [cancelling, setCancelling] = useState<ScheduledTransfer | null>(null);
  const queryClient = useQueryClient();

  const cancel = useMutation<ScheduledTransfer, ApiError, string>({
    mutationFn: (id) =>
      unwrap(api.POST("/api/v1/scheduled-transfers/{id}/cancel", { params: { path: { id } } })),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: keys.scheduled });
      toast.success("Scheduled payment cancelled");
      setCancelling(null);
    },
  });

  const active = (accounts.data ?? []).filter((account) => account.status === "ACTIVE");
  const sorted = [...(schedules.data ?? [])].sort((a, b) => {
    // Active ones first, soonest at the top; finished and cancelled ones after.
    if (a.status !== b.status) return a.status === "ACTIVE" ? -1 : b.status === "ACTIVE" ? 1 : 0;
    return (a.nextRunDate ?? a.startDate).localeCompare(b.nextRunDate ?? b.startDate);
  });

  return (
    <>
      <PageHeader
        title="Scheduled payments"
        description="Payments that run on their own, once or on a regular schedule."
        actions={<ScheduleDialog accounts={active} />}
      />
      <Panel>
        {schedules.isPending ? (
          <RowsSkeleton rows={4} />
        ) : schedules.isError ? (
          <ErrorState error={schedules.error} onRetry={() => schedules.refetch()} />
        ) : sorted.length === 0 ? (
          <EmptyState
            icon={<CalendarClock />}
            title="No scheduled payments"
            description="Pay rent, bills or your savings automatically on the days you choose."
          />
        ) : (
          <Table>
            <THead>
              <TR>
                <TH>Recipient</TH>
                <TH className="hidden md:table-cell">Repeats</TH>
                <TH>Next payment</TH>
                <TH className="text-right">Amount</TH>
                <TH className="hidden sm:table-cell">Status</TH>
                <TH>
                  <span className="sr-only">Actions</span>
                </TH>
              </TR>
            </THead>
            <TBody>
              {sorted.map((schedule) => (
                <TR key={schedule.id}>
                  <TD className="w-full max-w-0">
                    <span className="block truncate font-medium">
                      {schedule.destinationHolderName ?? "Recipient"}
                      {schedule.description && (
                        <span className="font-normal text-muted"> · {schedule.description}</span>
                      )}
                    </span>
                    <AccountNumber value={schedule.destinationAccountNumber} className="text-xs text-muted" />
                    {schedule.lastFailureReason && schedule.status === "ACTIVE" && (
                      <span className="mt-0.5 block text-xs text-danger">
                        Last attempt failed: {schedule.lastFailureReason}
                      </span>
                    )}
                  </TD>
                  <TD className="hidden whitespace-nowrap text-muted md:table-cell">
                    {FREQUENCY_LABEL[schedule.frequency]}
                    {schedule.endDate && (
                      <span className="block text-xs">until {formatDate(schedule.endDate)}</span>
                    )}
                  </TD>
                  <TD className="whitespace-nowrap">
                    {schedule.status === "ACTIVE" && schedule.nextRunDate ? (
                      formatDate(schedule.nextRunDate)
                    ) : (
                      <span className="text-muted">—</span>
                    )}
                    <span className="block text-xs text-muted">
                      {schedule.occurrencesHandled} {schedule.occurrencesHandled === 1 ? "run" : "runs"} so
                      far
                    </span>
                  </TD>
                  <TD className="text-right">
                    <Amount value={schedule.amount} className="font-medium" />
                  </TD>
                  <TD className="hidden sm:table-cell">
                    <ScheduleStatusBadge status={schedule.status} />
                  </TD>
                  <TD className="text-right">
                    {schedule.status === "ACTIVE" && (
                      <Button variant="ghost" size="sm" onClick={() => setCancelling(schedule)}>
                        Cancel
                      </Button>
                    )}
                  </TD>
                </TR>
              ))}
            </TBody>
          </Table>
        )}
      </Panel>

      <ConfirmDialog
        open={cancelling !== null}
        onOpenChange={(open) => {
          if (!open) {
            setCancelling(null);
            cancel.reset();
          }
        }}
        title="Cancel this scheduled payment?"
        description={
          cancelling
            ? `${formatMoney(cancelling.amount)} to ${cancelling.destinationHolderName ?? "the recipient"}, ${humanize(cancelling.frequency).toLowerCase()}. Payments already made are not affected.`
            : undefined
        }
        confirmLabel="Cancel payment"
        onConfirm={() => cancelling && cancel.mutate(cancelling.id)}
        pending={cancel.isPending}
        error={cancel.error}
      />
    </>
  );
}
