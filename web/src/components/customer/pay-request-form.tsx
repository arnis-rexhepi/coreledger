"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, Clock3 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { ErrorState, FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Field } from "@/components/ui/field";
import { Skeleton } from "@/components/ui/skeleton";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Money, Transaction } from "@/lib/api/types";
import { formatMoney } from "@/lib/format";
import { invalidateMoney } from "@/lib/invalidate";
import { toMinor } from "@/lib/money";
import { useAccounts } from "@/lib/queries";
import { useIdempotencyKey } from "@/lib/use-idempotency-key";
import { AccountSelect } from "./account-select";

/** Pays a "pay me" link from one of the signed-in customer's accounts in the same currency. */
export function PayRequestForm({ code, amount }: { code: string; amount: Money }) {
  const accounts = useAccounts();
  const queryClient = useQueryClient();
  const idempotency = useIdempotencyKey();
  const usable = (accounts.data ?? []).filter(
    (account) => account.status === "ACTIVE" && account.currency === amount.currency,
  );
  const [chosen, setChosen] = useState("");
  const fromId = chosen || usable[0]?.id || "";
  const from = usable.find((account) => account.id === fromId);

  const pay = useMutation<Transaction, ApiError>({
    mutationFn: () => {
      const body = { sourceAccountId: fromId };
      return unwrap(
        api.POST("/api/v1/payment-requests/public/{code}/pay", {
          params: { path: { code }, header: { "Idempotency-Key": idempotency.keyFor({ code, ...body }) } },
          body,
        }),
      );
    },
    onSuccess: async () => {
      idempotency.reset();
      await invalidateMoney(queryClient);
    },
  });

  if (pay.data) {
    const held = pay.data.status === "PENDING_REVIEW";
    return (
      <div className="text-center">
        {held ? (
          <Clock3 className="mx-auto size-8 text-warning" aria-hidden="true" />
        ) : (
          <CheckCircle2 className="mx-auto size-8 text-credit" aria-hidden="true" />
        )}
        <h2 className="mt-3 text-base font-semibold tracking-tight">{held ? "Payment on hold" : "Paid"}</h2>
        <p className="mx-auto mt-1 max-w-xs text-sm text-muted">
          {held
            ? "The money is set aside while we run a routine check. It will be sent, or returned to you, shortly."
            : `${formatMoney(pay.data.amount)} has been sent.`}
        </p>
        <Button asChild variant="secondary" className="mt-5">
          <Link href="/dashboard">Go to your overview</Link>
        </Button>
      </div>
    );
  }

  if (accounts.isPending) return <Skeleton className="h-28 rounded-md" />;
  if (accounts.isError) return <ErrorState error={accounts.error} onRetry={() => accounts.refetch()} />;
  if (usable.length === 0) {
    return (
      <p className="text-center text-sm text-muted">
        You need an active {amount.currency} account to pay this.{" "}
        <Link href="/dashboard" className="font-medium text-brand hover:underline">
          Open one from your overview
        </Link>
        .
      </p>
    );
  }

  const short = from ? toMinor(from.balance.amount) < toMinor(amount.amount) : false;
  return (
    <div className="space-y-4">
      <Field
        label="Pay from"
        error={short ? `Not enough money. ${from!.name} has ${formatMoney(from!.balance)}.` : undefined}
      >
        <AccountSelect accounts={usable} value={fromId} onChange={setChosen} />
      </Field>
      {pay.error && <FormError error={pay.error} />}
      <Button
        size="lg"
        className="w-full"
        onClick={() => pay.mutate()}
        loading={pay.isPending}
        disabled={short}
      >
        Pay {formatMoney(amount)}
      </Button>
    </div>
  );
}
