"use client";

import { Check, CircleAlert } from "lucide-react";
import { Spinner } from "@/components/ui/spinner";
import { ApiError } from "@/lib/api/errors";
import type { AccountLookup } from "@/lib/api/types";

export type RecipientCheck =
  | { state: "idle" }
  | { state: "checking" }
  | { state: "ok"; recipient: AccountLookup }
  | { state: "problem"; message: string };

/**
 * Turns the account lookup into one clear message: who will receive the money, or why the
 * number can't be used.
 */
export function checkRecipient(options: {
  number: string;
  sourceNumber?: string;
  sourceCurrency?: string;
  lookup: { data?: AccountLookup; error: unknown; isFetching: boolean };
}): RecipientCheck {
  const { number, sourceNumber, sourceCurrency, lookup } = options;
  if (number.length < 20) return { state: "idle" };
  if (number === sourceNumber)
    return { state: "problem", message: "That's the account you're sending from." };
  if (lookup.isFetching && !lookup.data) return { state: "checking" };
  if (lookup.error) {
    const notFound = lookup.error instanceof ApiError && lookup.error.status === 404;
    return {
      state: "problem",
      message: notFound
        ? "No account has this number. Check it and try again."
        : lookup.error instanceof ApiError && lookup.error.code === "VALIDATION_FAILED"
          ? "This doesn't look like a CoreLedger account number."
          : "We couldn't check this account right now.",
    };
  }
  const recipient = lookup.data;
  if (!recipient) return { state: "checking" };
  if (!recipient.canReceive)
    return { state: "problem", message: "This account can't receive payments right now." };
  if (sourceCurrency && recipient.currency !== sourceCurrency) {
    return {
      state: "problem",
      message: `This account holds ${recipient.currency}, and you're sending ${sourceCurrency}. Exchange the money first, or send from a ${recipient.currency} account.`,
    };
  }
  return { state: "ok", recipient };
}

export function RecipientStatus({ check }: { check: RecipientCheck }) {
  if (check.state === "idle") return null;
  if (check.state === "checking") {
    return (
      <p className="flex items-center gap-2 text-xs text-muted">
        <Spinner className="size-3" /> Checking account…
      </p>
    );
  }
  if (check.state === "problem") {
    return (
      <p className="flex items-start gap-1.5 text-xs font-medium text-danger" role="alert">
        <CircleAlert className="mt-px size-3.5 shrink-0" /> {check.message}
      </p>
    );
  }
  return (
    <p className="flex items-center gap-1.5 text-xs text-credit">
      <Check className="size-3.5" />
      <span>
        Account holder: <span className="font-semibold">{check.recipient.holderName}</span> ·{" "}
        {check.recipient.currency}
      </span>
    </p>
  );
}
