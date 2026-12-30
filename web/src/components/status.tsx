import type { AccountStatus, ScheduleStatus, TransactionStatus } from "@/lib/api/types";
import { Badge, type BadgeTone } from "./ui/badge";

const ACCOUNT: Record<AccountStatus, { tone: BadgeTone; label: string }> = {
  ACTIVE: { tone: "positive", label: "Active" },
  FROZEN: { tone: "info", label: "Frozen" },
  CLOSED: { tone: "neutral", label: "Closed" },
};

const TRANSACTION: Record<TransactionStatus, { tone: BadgeTone; label: string }> = {
  COMPLETED: { tone: "neutral", label: "Completed" },
  PENDING_REVIEW: { tone: "warning", label: "In review" },
  REJECTED: { tone: "danger", label: "Returned" },
};

const SCHEDULE: Record<ScheduleStatus, { tone: BadgeTone; label: string }> = {
  ACTIVE: { tone: "positive", label: "Active" },
  COMPLETED: { tone: "neutral", label: "Finished" },
  CANCELLED: { tone: "outline", label: "Cancelled" },
};

export function AccountStatusBadge({ status }: { status: AccountStatus }) {
  const { tone, label } = ACCOUNT[status];
  return (
    <Badge tone={tone} dot={status !== "ACTIVE"}>
      {label}
    </Badge>
  );
}

export function TransactionStatusBadge({ status }: { status: TransactionStatus }) {
  const { tone, label } = TRANSACTION[status];
  return (
    <Badge tone={tone} dot={status !== "COMPLETED"}>
      {label}
    </Badge>
  );
}

export function ScheduleStatusBadge({ status }: { status: ScheduleStatus }) {
  const { tone, label } = SCHEDULE[status];
  return <Badge tone={tone}>{label}</Badge>;
}
