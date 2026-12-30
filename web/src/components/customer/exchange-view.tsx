"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ArrowDown, ArrowLeftRight, CheckCircle2 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Amount } from "@/components/money";
import { EmptyState, ErrorState, FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Field } from "@/components/ui/field";
import { InputWithSuffix } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Spinner } from "@/components/ui/spinner";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Transaction } from "@/lib/api/types";
import { formatMoney } from "@/lib/format";
import { invalidateMoney } from "@/lib/invalidate";
import { normalizeAmount, toMinor } from "@/lib/money";
import { useAccounts, useQuote } from "@/lib/queries";
import { useDebounced } from "@/lib/use-debounced";
import { useIdempotencyKey } from "@/lib/use-idempotency-key";
import { AccountSelect } from "./account-select";
import { OpenAccountDialog } from "./open-account-dialog";

/** Convert money between two of the customer's accounts in different currencies, at the stored rate. */
export function ExchangeView() {
  const accounts = useAccounts();
  const queryClient = useQueryClient();
  const idempotency = useIdempotencyKey();
  const active = (accounts.data ?? []).filter((account) => account.status === "ACTIVE");

  const [fromChoice, setFromChoice] = useState("");
  const [toChoice, setToChoice] = useState("");
  const [amountInput, setAmountInput] = useState("");
  const [done, setDone] = useState<Transaction | null>(null);

  // Until the user picks, use the first account and the first one in a different currency.
  const from = active.find((account) => account.id === fromChoice) ?? active[0];
  const targets = active.filter((account) => account.currency !== from?.currency);
  const to = targets.find((account) => account.id === toChoice) ?? targets[0];
  const amount = normalizeAmount(useDebounced(amountInput, 300));
  const quote = useQuote(from?.currency, to?.currency, amount);

  let amountError: string | undefined;
  if (amount && from && toMinor(amount) > toMinor(from.balance.amount)) {
    amountError = `Not enough money. ${from.name} has ${formatMoney(from.balance)}.`;
  } else if (amount && from && toMinor(amount) > toMinor(from.availableToday.amount)) {
    amountError = `That's over today's limit of ${formatMoney(from.dailyLimit)}.`;
  }

  const mutation = useMutation<Transaction, ApiError>({
    mutationFn: () => {
      const body = { sourceAccountId: from!.id, destinationAccountId: to!.id, amount: amount! };
      return unwrap(
        api.POST("/api/v1/exchanges", {
          params: { header: { "Idempotency-Key": idempotency.keyFor(body) } },
          body,
        }),
      );
    },
    onSuccess: async (transaction) => {
      idempotency.reset();
      await invalidateMoney(queryClient);
      setDone(transaction);
      setAmountInput("");
      toast.success("Exchange complete");
    },
  });

  const currencies = new Set(active.map((account) => account.currency));
  const canSubmit = Boolean(from && to && amount && !amountError && quote.data && !quote.isPlaceholderData);

  return (
    <>
      <PageHeader title="Exchange" description="Move money between your accounts in different currencies." />
      <div className="max-w-xl">
        {accounts.isPending ? (
          <Skeleton className="h-96 rounded-lg" />
        ) : accounts.isError ? (
          <Panel>
            <ErrorState error={accounts.error} onRetry={() => accounts.refetch()} />
          </Panel>
        ) : currencies.size < 2 ? (
          <Panel>
            <EmptyState
              icon={<ArrowLeftRight />}
              title="You need accounts in two currencies"
              description="Open an account in another currency, then you can exchange between them."
              action={<OpenAccountDialog variant="primary" />}
            />
          </Panel>
        ) : done ? (
          <Panel bodyClassName="px-6 py-10 text-center">
            <CheckCircle2 className="mx-auto size-8 text-credit" aria-hidden="true" />
            <h2 className="mt-4 text-lg font-semibold tracking-tight">Exchange complete</h2>
            <p className="mt-1 text-sm text-muted">
              <Amount value={done.amount} className="font-medium text-ink" /> became{" "}
              {done.counterAmount && <Amount value={done.counterAmount} className="font-medium text-ink" />}{" "}
              at {done.exchangeRate}.
            </p>
            <div className="mt-6 flex justify-center gap-2">
              <Button variant="secondary" onClick={() => setDone(null)}>
                New exchange
              </Button>
              {done.destination.accountId && (
                <Button asChild>
                  <Link href={`/accounts/${done.destination.accountId}`}>View account</Link>
                </Button>
              )}
            </div>
          </Panel>
        ) : (
          <Panel bodyClassName="p-5 sm:p-6">
            <form
              className="space-y-5"
              onSubmit={(event) => {
                event.preventDefault();
                if (canSubmit) mutation.mutate();
              }}
              noValidate
            >
              <Field label="From">
                <AccountSelect accounts={active} value={from?.id ?? ""} onChange={setFromChoice} />
              </Field>
              <Field label="You exchange" error={amountError ?? mutation.error?.fieldMessage("amount")}>
                <InputWithSuffix
                  suffix={from?.currency ?? ""}
                  inputMode="decimal"
                  placeholder="0.00"
                  value={amountInput}
                  onChange={(event) => setAmountInput(event.target.value)}
                />
              </Field>

              <div className="flex items-center gap-3 text-xs text-muted">
                <span className="flex size-7 items-center justify-center rounded-full border border-rule bg-sunken">
                  <ArrowDown className="size-3.5" />
                </span>
                {quote.data && !quote.isPlaceholderData ? (
                  <span className="figures">
                    1 {from?.currency} = {quote.data.rate} {to?.currency}
                  </span>
                ) : quote.isFetching ? (
                  <span className="flex items-center gap-1.5">
                    <Spinner className="size-3" /> Getting the rate…
                  </span>
                ) : (
                  <span>Enter an amount to see the rate</span>
                )}
              </div>

              <Field label="To">
                <AccountSelect accounts={targets} value={to?.id ?? ""} onChange={setToChoice} />
              </Field>

              <div className="rounded-md bg-sunken px-4 py-3.5">
                <p className="text-xs text-muted">You receive</p>
                <p className="mt-0.5 text-2xl font-semibold tracking-tight">
                  {quote.data && amount ? (
                    <Amount
                      value={quote.data.target}
                      className={quote.isPlaceholderData ? "text-faint" : undefined}
                    />
                  ) : (
                    <span className="text-faint">
                      {to ? formatMoney({ amount: "0", currency: to.currency }) : "—"}
                    </span>
                  )}
                </p>
              </div>

              {quote.error && <FormError error={quote.error} />}
              {mutation.error && !mutation.error.fieldMessage("amount") && (
                <FormError error={mutation.error} />
              )}

              <div className="flex justify-end border-t border-rule pt-5">
                <Button type="submit" size="lg" disabled={!canSubmit} loading={mutation.isPending}>
                  Exchange
                  {amount && from && ` ${formatMoney({ amount, currency: from.currency })}`}
                </Button>
              </div>
            </form>
          </Panel>
        )}
      </div>
    </>
  );
}
