"use client";

import { ScrollText, X } from "lucide-react";
import { useState } from "react";
import { JsonBlock } from "@/components/json-block";
import { DetailList, PageHeader, Panel } from "@/components/layout-parts";
import { DemoPrivacyNote } from "@/components/staff/demo-privacy-note";
import { Pagination } from "@/components/pagination";
import { EmptyState, ErrorState, RowsSkeleton } from "@/components/states";
import { Badge, type BadgeTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent } from "@/components/ui/dialog";
import { Select } from "@/components/ui/input";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import type { AuditAction, AuditEntry } from "@/lib/api/types";
import { formatDate, formatDateTime, formatTime, humanize } from "@/lib/format";
import { useAuditLog } from "@/lib/queries";
import { cn } from "@/lib/utils";

// Grouped so the filter reads like a menu rather than one long list.
const ACTION_GROUPS: { label: string; actions: AuditAction[] }[] = [
  {
    label: "Sign-in",
    actions: [
      "USER_REGISTERED",
      "LOGIN_SUCCEEDED",
      "LOGIN_FAILED",
      "LOGIN_LOCKED",
      "LOGOUT",
      "REFRESH_TOKEN_REUSED",
    ],
  },
  {
    label: "Accounts",
    actions: [
      "ACCOUNT_OPENED",
      "ACCOUNT_FROZEN",
      "ACCOUNT_UNFROZEN",
      "ACCOUNT_CLOSED",
      "ACCOUNT_LIMIT_CHANGED",
    ],
  },
  { label: "Money", actions: ["DEPOSIT", "WITHDRAWAL", "TRANSFER", "EXCHANGE"] },
  { label: "Reviews", actions: ["TRANSACTION_HELD", "TRANSACTION_APPROVED", "TRANSACTION_REJECTED"] },
  {
    label: "Scheduled",
    actions: [
      "SCHEDULED_TRANSFER_CREATED",
      "SCHEDULED_TRANSFER_CANCELLED",
      "SCHEDULED_TRANSFER_EXECUTED",
      "SCHEDULED_TRANSFER_FAILED",
    ],
  },
  { label: "Other", actions: ["STATEMENT_DOWNLOADED", "RECONCILIATION_RUN"] },
];

const ALERT_ACTIONS = new Set<AuditAction>([
  "LOGIN_FAILED",
  "LOGIN_LOCKED",
  "REFRESH_TOKEN_REUSED",
  "TRANSACTION_HELD",
]);
const STAFF_ACTIONS = new Set<AuditAction>([
  "ACCOUNT_FROZEN",
  "ACCOUNT_UNFROZEN",
  "ACCOUNT_CLOSED",
  "ACCOUNT_LIMIT_CHANGED",
  "TRANSACTION_APPROVED",
  "TRANSACTION_REJECTED",
]);

function toneFor(action: AuditAction): BadgeTone {
  if (ALERT_ACTIONS.has(action)) return "warning";
  if (STAFF_ACTIONS.has(action)) return "info";
  return "neutral";
}

function shortId(id: string | null | undefined) {
  return id ? `${id.slice(0, 8)}…` : "—";
}

/** The append-only record of who did what, when and from where. */
export function AuditView({ initialTargetId }: { initialTargetId?: string }) {
  const [action, setAction] = useState<AuditAction | "">("");
  const [targetId, setTargetId] = useState(initialTargetId ?? "");
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<AuditEntry | null>(null);
  const log = useAuditLog({ action: action || undefined, targetId: targetId || undefined }, page);

  return (
    <>
      <PageHeader
        title="Audit log"
        description="Every action by customers, staff and the system. Entries can't be changed or deleted."
      />
      <DemoPrivacyNote>
        IP addresses are hidden here, and people who opened their own account appear with a masked email.
        Staff in a real bank see full details.
      </DemoPrivacyNote>
      <Panel>
        <div className="flex flex-wrap items-center gap-3 border-b border-rule p-3">
          <div className="w-64">
            <Select
              value={action}
              onChange={(event) => {
                setAction(event.target.value as AuditAction | "");
                setPage(0);
              }}
              aria-label="Filter by action"
            >
              <option value="">All actions</option>
              {ACTION_GROUPS.map((group) => (
                <optgroup key={group.label} label={group.label}>
                  {group.actions.map((item) => (
                    <option key={item} value={item}>
                      {humanize(item)}
                    </option>
                  ))}
                </optgroup>
              ))}
            </Select>
          </div>
          {targetId && (
            <Badge tone="outline" className="h-7 gap-1 pr-1 text-xs">
              Target <span className="font-mono">{shortId(targetId)}</span>
              <button
                type="button"
                onClick={() => setTargetId("")}
                className="cursor-pointer rounded-sm p-0.5 hover:bg-sunken"
                aria-label="Clear target filter"
              >
                <X className="size-3" />
              </button>
            </Badge>
          )}
        </div>

        {log.isPending ? (
          <RowsSkeleton rows={10} />
        ) : log.isError ? (
          <ErrorState error={log.error} onRetry={() => log.refetch()} />
        ) : log.data.items.length === 0 ? (
          <EmptyState icon={<ScrollText />} title="No entries" description="Nothing matches these filters." />
        ) : (
          <>
            <Table>
              <THead>
                <TR>
                  <TH>When</TH>
                  <TH>Who</TH>
                  <TH>Action</TH>
                  <TH className="hidden md:table-cell">Target</TH>
                  <TH className="hidden lg:table-cell">IP address</TH>
                  <TH>
                    <span className="sr-only">Details</span>
                  </TH>
                </TR>
              </THead>
              <TBody className={cn(log.isPlaceholderData && "opacity-60")}>
                {log.data.items.map((entry) => (
                  <TR key={entry.id}>
                    <TD className="whitespace-nowrap">
                      <span className="block">{formatDate(entry.occurredAt)}</span>
                      <span className="figures text-xs text-muted">{formatTime(entry.occurredAt)}</span>
                    </TD>
                    <TD className="max-w-56">
                      <span className="block truncate">{entry.actorEmail ?? "System"}</span>
                      <span className="text-xs text-muted">
                        {entry.actorRole ? humanize(entry.actorRole) : "Automated"}
                      </span>
                    </TD>
                    <TD>
                      <Badge tone={toneFor(entry.action)}>{humanize(entry.action)}</Badge>
                    </TD>
                    <TD className="hidden text-muted md:table-cell">
                      {entry.targetType ? (
                        <>
                          <span className="block text-ink">{humanize(entry.targetType)}</span>
                          <span className="font-mono text-xs">{shortId(entry.targetId)}</span>
                        </>
                      ) : (
                        "—"
                      )}
                    </TD>
                    <TD className="hidden font-mono text-xs text-muted lg:table-cell">
                      {entry.ipAddress ?? "—"}
                    </TD>
                    <TD className="text-right">
                      <Button variant="ghost" size="sm" onClick={() => setOpen(entry)}>
                        Details
                      </Button>
                    </TD>
                  </TR>
                ))}
              </TBody>
            </Table>
            <Pagination
              page={log.data.page}
              totalPages={log.data.totalPages}
              totalItems={log.data.totalItems}
              onPageChange={setPage}
              busy={log.isFetching}
            />
          </>
        )}
      </Panel>

      <Dialog open={open !== null} onOpenChange={(next) => !next && setOpen(null)}>
        {open && (
          <DialogContent
            title={humanize(open.action)}
            description={formatDateTime(open.occurredAt)}
            size="lg"
          >
            <DetailList
              items={[
                { label: "Actor", value: open.actorEmail ?? "System" },
                {
                  label: "Actor ID",
                  value: <span className="font-mono text-xs">{open.actorId ?? "—"}</span>,
                },
                { label: "Target", value: open.targetType ? humanize(open.targetType) : "—" },
                {
                  label: "Target ID",
                  value: <span className="font-mono text-xs break-all">{open.targetId ?? "—"}</span>,
                },
                {
                  label: "IP address",
                  value: <span className="font-mono text-xs">{open.ipAddress ?? "—"}</span>,
                },
                { label: "Entry number", value: <span className="figures">#{open.id}</span> },
              ]}
            />
            <p className="mt-5 mb-2 text-xs font-medium text-muted">Details</p>
            <JsonBlock value={open.details} />
          </DialogContent>
        )}
      </Dialog>
    </>
  );
}
