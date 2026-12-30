"use client";

import { Scale } from "lucide-react";
import { useState } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { EmptyState, ErrorState, Notice, RowsSkeleton } from "@/components/states";
import { Badge } from "@/components/ui/badge";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import type { ReconciliationReport } from "@/lib/api/types";
import { formatDateTime } from "@/lib/format";
import { fromMinor } from "@/lib/money";
import { useReconciliationRuns } from "@/lib/queries";
import { cn } from "@/lib/utils";
import { ReconciliationVerdict, RunReconciliationButton } from "./reconciliation-summary";

function duration(report: ReconciliationReport) {
  const ms = new Date(report.finishedAt).getTime() - new Date(report.startedAt).getTime();
  return ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1)} s`;
}

function RunDetail({ report }: { report: ReconciliationReport }) {
  return (
    <div className="space-y-6">
      <Panel bodyClassName="p-5">
        <ReconciliationVerdict report={report} />
      </Panel>
      <Panel title="Sum of entries per currency" description="Each must be exactly zero">
        <Table>
          <THead>
            <TR>
              <TH>Currency</TH>
              <TH className="text-right">Entries</TH>
              <TH className="text-right">Sum</TH>
            </TR>
          </THead>
          <TBody>
            {report.currencyTotals.map((total) => (
              <TR key={total.currency}>
                <TD className="font-mono text-xs">{total.currency}</TD>
                <TD className="figures text-right text-muted">{total.entries.toLocaleString("en-US")}</TD>
                <TD
                  className={cn(
                    "figures text-right font-mono font-medium",
                    total.totalMinor === 0 ? "text-credit" : "text-danger",
                  )}
                >
                  {fromMinor(BigInt(total.totalMinor))}
                </TD>
              </TR>
            ))}
          </TBody>
        </Table>
      </Panel>
      {report.mismatches.length > 0 && (
        <Panel title="Problems found">
          <Table>
            <THead>
              <TR>
                <TH>Check</TH>
                <TH>Reference</TH>
                <TH className="text-right">Expected</TH>
                <TH className="text-right">Actual</TH>
              </TR>
            </THead>
            <TBody>
              {report.mismatches.map((mismatch, index) => (
                <TR key={index}>
                  <TD>{mismatch.kind}</TD>
                  <TD className="font-mono text-xs">{mismatch.reference}</TD>
                  <TD className="figures text-right font-mono">{mismatch.expected}</TD>
                  <TD className="figures text-right font-mono text-danger">{mismatch.actual}</TD>
                </TR>
              ))}
            </TBody>
          </Table>
        </Panel>
      )}
    </div>
  );
}

/** Proof the books balance: every run of the reconciliation job and what it found. */
export function ReconciliationView() {
  const runs = useReconciliationRuns();
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const selected = runs.data?.find((run) => run.id === selectedId) ?? runs.data?.[0];

  return (
    <>
      <PageHeader
        title="Reconciliation"
        description="Re-adds every ledger entry and compares it with the stored balances. Runs nightly and on demand."
        actions={<RunReconciliationButton size="md" />}
      />
      <Notice className="mb-6">
        Three checks: entries in each currency sum to zero, every transaction&apos;s own entries sum to zero,
        and each account&apos;s stored balance equals the sum of its entries.
      </Notice>
      {runs.isPending ? (
        <Panel>
          <RowsSkeleton rows={5} />
        </Panel>
      ) : runs.isError ? (
        <Panel>
          <ErrorState error={runs.error} onRetry={() => runs.refetch()} />
        </Panel>
      ) : runs.data.length === 0 || !selected ? (
        <Panel>
          <EmptyState icon={<Scale />} title="No runs yet" description="Start one with “Run now”." />
        </Panel>
      ) : (
        <div className="grid gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]">
          <Panel title="Runs">
            <ul className="divide-y divide-rule">
              {runs.data.map((run) => (
                <li key={run.id}>
                  <button
                    type="button"
                    onClick={() => setSelectedId(run.id)}
                    aria-current={run.id === selected.id ? "true" : undefined}
                    className={cn(
                      "flex w-full cursor-pointer items-center justify-between gap-3 px-5 py-3 text-left transition-colors hover:bg-sunken/60",
                      run.id === selected.id && "bg-sunken",
                    )}
                  >
                    <span>
                      <span className="figures block text-[0.8125rem]">{formatDateTime(run.startedAt)}</span>
                      <span className="text-xs text-muted">
                        {run.triggeredBy ?? "Scheduled"} · {duration(run)}
                      </span>
                    </span>
                    {run.status === "BALANCED" ? (
                      <Badge tone="positive">Balanced</Badge>
                    ) : (
                      <Badge tone="danger" dot>
                        Mismatch
                      </Badge>
                    )}
                  </button>
                </li>
              ))}
            </ul>
          </Panel>
          <RunDetail report={selected} />
        </div>
      )}
    </>
  );
}
