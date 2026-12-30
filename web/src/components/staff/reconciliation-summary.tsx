"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, CircleAlert, Play } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { ReconciliationReport } from "@/lib/api/types";
import { formatRelative } from "@/lib/format";
import { keys } from "@/lib/queries";

/** Runs a reconciliation now and refreshes the screens that show its result. */
export function useRunReconciliation() {
  const queryClient = useQueryClient();
  return useMutation<ReconciliationReport, ApiError>({
    mutationFn: () => unwrap(api.POST("/api/v1/admin/reconciliation")),
    onSuccess: async (report) => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: keys.admin.reconciliation }),
        queryClient.invalidateQueries({ queryKey: keys.admin.overview }),
      ]);
      if (report.status === "BALANCED") {
        toast.success("Books balance", {
          description: `${report.entriesChecked.toLocaleString("en-US")} entries checked`,
        });
      } else {
        toast.error("Mismatch found", {
          description: `${report.mismatches.length} problem(s) need attention`,
        });
      }
    },
    onError: (error) => toast.error("Reconciliation failed", { description: error.message }),
  });
}

/** A one-line verdict on the books: balanced or not, and when that was checked. */
export function ReconciliationVerdict({ report }: { report: ReconciliationReport | null | undefined }) {
  if (!report) {
    return <p className="text-[0.8125rem] text-muted">No reconciliation has run yet.</p>;
  }
  const balanced = report.status === "BALANCED";
  return (
    <div className="flex items-start gap-3">
      {balanced ? (
        <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-credit" aria-hidden="true" />
      ) : (
        <CircleAlert className="mt-0.5 size-5 shrink-0 text-danger" aria-hidden="true" />
      )}
      <div>
        <p className="text-sm font-semibold">{balanced ? "Books balance" : "Mismatch found"}</p>
        <p className="text-xs text-muted">
          {report.entriesChecked.toLocaleString("en-US")} entries and{" "}
          {report.accountsChecked.toLocaleString("en-US")} accounts checked{" "}
          {formatRelative(report.finishedAt)}
          {report.triggeredBy ? ` · ${report.triggeredBy}` : ""}
        </p>
      </div>
    </div>
  );
}

export function RunReconciliationButton({ size = "sm" }: { size?: "sm" | "md" }) {
  const run = useRunReconciliation();
  return (
    <Button variant="secondary" size={size} onClick={() => run.mutate()} loading={run.isPending}>
      {!run.isPending && <Play />}
      Run now
    </Button>
  );
}
