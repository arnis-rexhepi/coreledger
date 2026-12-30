"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { CreditCard, Lock } from "lucide-react";
import { useState, type FormEvent, type ReactNode } from "react";
import { toast } from "sonner";
import { Amount } from "@/components/money";
import { FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter, DialogTrigger } from "@/components/ui/dialog";
import { Field } from "@/components/ui/field";
import { Input, InputWithSuffix } from "@/components/ui/input";
import { Segmented } from "@/components/ui/segmented";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Account, Transaction } from "@/lib/api/types";
import { formatMoney } from "@/lib/format";
import { invalidateMoney } from "@/lib/invalidate";
import { normalizeAmount, toMinor } from "@/lib/money";
import { useTopUpOptions } from "@/lib/queries";
import { useIdempotencyKey } from "@/lib/use-idempotency-key";

type Kind = "deposit" | "withdrawal";
type Method = "card" | "cash";

const COPY: Record<Kind, { title: string; description: string; action: string; reference: string }> = {
  deposit: {
    title: "Add money",
    description: "Simulates paying cash in at a branch. No real money is involved.",
    action: "Add money",
    reference: "Cash deposit",
  },
  withdrawal: {
    title: "Withdraw cash",
    description: "Simulates taking cash out at a branch or ATM.",
    action: "Withdraw",
    reference: "Cash withdrawal",
  },
};

const CARD_DESCRIPTION = "Pay with a test card on Stripe's secure page. No real card is ever charged.";

/** Add money (by test card or simulated cash) or withdraw simulated cash for one account. */
export function CashDialog({ kind, account, trigger }: { kind: Kind; account: Account; trigger: ReactNode }) {
  const copy = COPY[kind];
  const topUps = useTopUpOptions();
  const cardAvailable = kind === "deposit" && topUps.data?.enabled === true;
  const [open, setOpen] = useState(false);
  const [method, setMethod] = useState<Method>("card");
  const [amountInput, setAmountInput] = useState("");
  const [description, setDescription] = useState("");
  const [touched, setTouched] = useState(false);
  const idempotency = useIdempotencyKey();
  const queryClient = useQueryClient();

  const byCard = cardAvailable && method === "card";
  const amount = normalizeAmount(amountInput);
  const overBalance =
    kind === "withdrawal" && amount !== null && toMinor(amount) > toMinor(account.balance.amount);
  const limits = topUps.data;
  const outsideCardLimits =
    byCard &&
    amount !== null &&
    limits !== undefined &&
    (toMinor(amount) < toMinor(limits.minAmount) || toMinor(amount) > toMinor(limits.maxAmount));

  const cash = useMutation<Transaction, ApiError>({
    mutationFn: () => {
      const body = { accountId: account.id, amount: amount!, description: description.trim() || undefined };
      const params = { header: { "Idempotency-Key": idempotency.keyFor(body) } };
      return unwrap(
        kind === "deposit"
          ? api.POST("/api/v1/deposits", { params, body })
          : api.POST("/api/v1/withdrawals", { params, body }),
      );
    },
    onSuccess: async (transaction) => {
      idempotency.reset();
      await invalidateMoney(queryClient);
      toast.success(kind === "deposit" ? "Money added" : "Cash withdrawn", {
        description: `${formatMoney(transaction.amount)} · ${account.name}`,
      });
      setOpen(false);
    },
  });

  const card = useMutation<{ checkoutUrl: string }, ApiError>({
    mutationFn: () =>
      unwrap(api.POST("/api/v1/top-ups", { body: { accountId: account.id, amount: amount! } })),
    // Stripe's page takes over from here, and sends the customer back to /top-ups/return.
    onSuccess: ({ checkoutUrl }) => window.location.assign(checkoutUrl),
  });

  const mutation = byCard ? card : cash;
  // Stays "busy" while the browser leaves for Stripe, so the button can't be pressed twice.
  const busy = mutation.isPending || card.isSuccess;

  function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (!amount || overBalance || outsideCardLimits) return;
    mutation.mutate();
  }

  const amountError =
    mutation.error?.fieldMessage("amount") ??
    (touched && !amount ? "Enter an amount, for example 50.00" : undefined) ??
    (overBalance ? `You can withdraw up to ${formatMoney(account.balance)}` : undefined) ??
    (outsideCardLimits && limits
      ? `A card top-up can be between ${formatMoney({ amount: limits.minAmount, currency: account.currency })} and ${formatMoney({ amount: limits.maxAmount, currency: account.currency })}`
      : undefined);

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        setOpen(next);
        if (next) {
          setMethod("card");
          setAmountInput("");
          setDescription("");
          setTouched(false);
          cash.reset();
          card.reset();
          idempotency.reset();
        }
      }}
    >
      <DialogTrigger asChild>{trigger}</DialogTrigger>
      <DialogContent title={copy.title} description={byCard ? CARD_DESCRIPTION : copy.description}>
        <form onSubmit={submit} className="space-y-4" noValidate>
          {cardAvailable && (
            <Segmented
              label="How to add money"
              value={method}
              onChange={(next) => {
                setMethod(next);
                cash.reset();
                card.reset();
              }}
              options={[
                { value: "card", label: "Test card" },
                { value: "cash", label: "Simulated cash" },
              ]}
            />
          )}
          <div className="flex items-center justify-between rounded-md bg-sunken px-3 py-2.5 text-[0.8125rem]">
            <span className="text-muted">{account.name}</span>
            <span>
              Balance <Amount value={account.balance} className="font-medium" />
            </span>
          </div>
          <Field label="Amount" error={amountError}>
            <InputWithSuffix
              suffix={account.currency}
              inputMode="decimal"
              placeholder="0.00"
              value={amountInput}
              onChange={(event) => setAmountInput(event.target.value)}
              autoFocus
            />
          </Field>
          {byCard ? (
            <div className="flex gap-2.5 rounded-md border border-rule px-3 py-2.5 text-[0.8125rem] text-ink-soft">
              <CreditCard className="mt-0.5 size-4 shrink-0 text-muted" aria-hidden="true" />
              <p>
                Use Stripe&apos;s test card <span className="font-mono text-ink">4242 4242 4242 4242</span>,
                any future expiry date and any three-digit CVC. The money arrives as soon as Stripe confirms
                the payment.
              </p>
            </div>
          ) : (
            <Field label="Reference" aside="Optional">
              <Input
                value={description}
                onChange={(event) => setDescription(event.target.value)}
                placeholder={copy.reference}
                maxLength={140}
              />
            </Field>
          )}
          {mutation.error && !mutation.error.fieldMessage("amount") && <FormError error={mutation.error} />}
          <DialogFooter>
            <DialogClose asChild>
              <Button variant="secondary" type="button">
                Cancel
              </Button>
            </DialogClose>
            <Button type="submit" loading={busy}>
              {byCard && <Lock />}
              {byCard ? "Continue to payment" : copy.action}
              {amount && ` ${formatMoney({ amount, currency: account.currency })}`}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
