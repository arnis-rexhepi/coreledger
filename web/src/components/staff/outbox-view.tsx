"use client";

import { Radio } from "lucide-react";
import { useState } from "react";
import { JsonBlock } from "@/components/json-block";
import { DetailList, PageHeader, Panel } from "@/components/layout-parts";
import { Pagination } from "@/components/pagination";
import { EmptyState, ErrorState, Notice, RowsSkeleton } from "@/components/states";
import { Badge } from "@/components/ui/badge";
import { Dialog, DialogContent } from "@/components/ui/dialog";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import type { OutboxEvent } from "@/lib/api/types";
import { formatDateTime, formatTime } from "@/lib/format";
import { useOutbox } from "@/lib/queries";
import { cn } from "@/lib/utils";

function EventStatus({ event }: { event: OutboxEvent }) {
  if (event.publishedAt) return <Badge tone="positive">Sent</Badge>;
  if (event.attempts > 0) {
    return (
      <Badge tone="danger" dot>
        Retrying · {event.attempts}
      </Badge>
    );
  }
  return (
    <Badge tone="warning" dot>
      Waiting
    </Badge>
  );
}

/**
 * The transactional outbox: events written in the same database transaction as the money
 * movement, and when the relay delivered each one to Kafka.
 */
export function OutboxView() {
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<OutboxEvent | null>(null);
  const outbox = useOutbox(page);

  return (
    <>
      <PageHeader
        title="Event outbox"
        description="Events are saved with the transaction that caused them, then delivered to Kafka. Updates every few seconds."
      />
      <Notice className="mb-6">
        Because the event and the money movement are committed together, an event can&apos;t be lost or sent
        for a transaction that rolled back. Delivery is at least once; consumers ignore duplicates by event
        ID.
      </Notice>
      <Panel>
        {outbox.isPending ? (
          <RowsSkeleton rows={10} />
        ) : outbox.isError ? (
          <ErrorState error={outbox.error} onRetry={() => outbox.refetch()} />
        ) : outbox.data.items.length === 0 ? (
          <EmptyState
            icon={<Radio />}
            title="No events yet"
            description="Events appear as soon as money moves."
          />
        ) : (
          <>
            <Table>
              <THead>
                <TR>
                  <TH>Created</TH>
                  <TH>Event</TH>
                  <TH className="hidden md:table-cell">Topic</TH>
                  <TH className="hidden lg:table-cell">Delivered</TH>
                  <TH>Status</TH>
                </TR>
              </THead>
              <TBody className={cn(outbox.isPlaceholderData && "opacity-60")}>
                {outbox.data.items.map((event) => (
                  <TR
                    key={event.id}
                    className="cursor-pointer hover:bg-sunken/60"
                    onClick={() => setOpen(event)}
                  >
                    <TD className="figures whitespace-nowrap text-muted">
                      {formatDateTime(event.createdAt)}
                    </TD>
                    <TD>
                      <span className="block font-medium">{event.eventType}</span>
                      <span className="font-mono text-xs whitespace-nowrap text-muted">
                        {event.aggregateType} {event.aggregateId.slice(0, 8)}…
                      </span>
                    </TD>
                    <TD className="hidden font-mono text-xs text-muted md:table-cell">{event.topic}</TD>
                    <TD className="figures hidden text-muted lg:table-cell">
                      {event.publishedAt ? formatTime(event.publishedAt) : "—"}
                    </TD>
                    <TD>
                      <EventStatus event={event} />
                    </TD>
                  </TR>
                ))}
              </TBody>
            </Table>
            <Pagination
              page={outbox.data.page}
              totalPages={outbox.data.totalPages}
              totalItems={outbox.data.totalItems}
              onPageChange={setPage}
            />
          </>
        )}
      </Panel>

      <Dialog open={open !== null} onOpenChange={(next) => !next && setOpen(null)}>
        {open && (
          <DialogContent title={open.eventType} description={`Event ${open.id}`} size="lg">
            <DetailList
              items={[
                { label: "Topic", value: <span className="font-mono text-xs">{open.topic}</span> },
                {
                  label: "Key",
                  value: <span className="font-mono text-xs break-all">{open.aggregateId}</span>,
                },
                { label: "Created", value: formatDateTime(open.createdAt) },
                {
                  label: "Delivered",
                  value: open.publishedAt ? formatDateTime(open.publishedAt) : "Not yet",
                },
                { label: "Attempts", value: open.attempts },
                ...(open.lastError
                  ? [{ label: "Last error", value: <span className="text-danger">{open.lastError}</span> }]
                  : []),
              ]}
            />
            <p className="mt-5 mb-2 text-xs font-medium text-muted">Payload</p>
            <JsonBlock value={open.payload} />
          </DialogContent>
        )}
      </Dialog>
    </>
  );
}
