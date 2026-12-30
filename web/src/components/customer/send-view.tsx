"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { CalendarClock, CheckCircle2, Clock3 } from "lucide-react";
import Link from "next/link";
import { useMemo, useState, type FormEvent } from "react";
import { DetailList, PageHeader, Panel } from "@/components/layout-parts";
import { AccountNumber, Amount } from "@/components/money";
import { EmptyState, ErrorState, FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Field } from "@/components/ui/field";
import { Input, InputWithSuffix } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Account, AccountLookup, Transaction } from "@/lib/api/types";
import { compactAccountNumber, formatAccountNumber, formatMoney } from "@/lib/format";
import { invalidateMoney } from "@/lib/invalidate";
import { normalizeAmount, toMinor } from "@/lib/money";
import { useAccountLookup, useAccounts } from "@/lib/queries";
import { useDebounced } from "@/lib/use-debounced";
import { useIdempotencyKey } from "@/lib/use-idempotency-key";
import { AccountSelect } from "./account-select";
import { ContactChips, ContactsPanel, SaveContactPrompt } from "./contacts";
import { checkRecipient, RecipientStatus } from "./recipient-status";

type Draft = { from: Account; recipient: AccountLookup; amount: string; description: string };

/** Send money: fill in the details, check them on a review step, then confirm. */
export function SendView({ initialFrom }: { initialFrom?: string }) {
  const accounts = useAccounts();
  const [draft, setDraft] = useState<Draft | null>(null);
  const [reviewing, setReviewing] = useState(false);
  const [result, setResult] = useState<Transaction | null>(null);
  const [formKey, setFormKey] = useState(0);

  const activeAccounts = (accounts.data ?? []).filter((account) => account.status === "ACTIVE");

  return (
    <>
      <PageHeader
        title="Send money"
        description="Pay anyone with a CoreLedger account, or move money between your own accounts."
        actions={
          <Button asChild variant="secondary">
            <Link href="/scheduled">
              <CalendarClock />
              Schedule a payment
            </Link>
          </Button>
        }
      />
      <div className="grid max-w-xl items-start gap-6 xl:max-w-none xl:grid-cols-[minmax(0,36rem)_minmax(0,1fr)]">
        <div>
          {accounts.isPending ? (
            <Skeleton className="h-96 rounded-lg" />
          ) : accounts.isError ? (
            <Panel>
              <ErrorState error={accounts.error} onRetry={() => accounts.refetch()} />
            </Panel>
          ) : activeAccounts.length === 0 ? (
            <Panel>
              <EmptyState
                title="No account can send money"
                description="You need an active account with money in it."
                action={
                  <Button asChild variant="secondary">
                    <Link href="/dashboard">Go to overview</Link>
                  </Button>
                }
              />
            </Panel>
          ) : result && draft ? (
            <SendResult
              transaction={result}
              recipient={draft.recipient}
              toOwnAccount={activeAccounts.some(
                (account) => account.accountNumber === draft.recipient.accountNumber,
              )}
              onAgain={() => {
                setResult(null);
                setDraft(null);
                setReviewing(false);
                setFormKey((key) => key + 1);
              }}
            />
          ) : draft && reviewing ? (
            <ReviewStep draft={draft} onBack={() => setReviewing(false)} onDone={setResult} />
          ) : (
            <DetailsStep
              key={formKey}
              accounts={activeAccounts}
              initial={draft}
              initialFrom={initialFrom}
              onContinue={(next) => {
                setDraft(next);
                setReviewing(true);
              }}
            />
          )}
        </div>
        <ContactsPanel />
      </div>
    </>
  );
}

function DetailsStep({
  accounts,
  initial,
  initialFrom,
  onContinue,
}: {
  accounts: Account[];
  initial: Draft | null;
  initialFrom?: string;
  onContinue: (draft: Draft) => void;
}) {
  const [fromId, setFromId] = useState(
    initial?.from.id ??
      (accounts.some((account) => account.id === initialFrom) ? initialFrom! : (accounts[0]?.id ?? "")),
  );
  const [numberInput, setNumberInput] = useState(
    initial ? formatAccountNumber(initial.recipient.accountNumber) : "",
  );
  const [amountInput, setAmountInput] = useState(initial?.amount ?? "");
  const [description, setDescription] = useState(initial?.description ?? "");
  const [touched, setTouched] = useState(false);

  const from = accounts.find((account) => account.id === fromId);
  const number = useDebounced(compactAccountNumber(numberInput), 350);
  const lookup = useAccountLookup(number);
  const check = checkRecipient({
    number,
    sourceNumber: from?.accountNumber,
    sourceCurrency: from?.currency,
    lookup,
  });

  const ownTargets = useMemo(
    () => accounts.filter((account) => account.id !== fromId && account.currency === from?.currency),
    [accounts, fromId, from?.currency],
  );

  const amount = normalizeAmount(amountInput);
  let amountError: string | undefined;
  if (touched && !amount) amountError = "Enter an amount, for example 25.00";
  else if (amount && from && toMinor(amount) > toMinor(from.balance.amount)) {
    amountError = `Not enough money. ${from.name} has ${formatMoney(from.balance)}.`;
  } else if (amount && from && toMinor(amount) > toMinor(from.availableToday.amount)) {
    amountError = `That's over today's limit. You can send up to ${formatMoney(from.availableToday)} more today.`;
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (!from || !amount || amountError || check.state !== "ok") return;
    onContinue({ from, recipient: check.recipient, amount, description: description.trim() });
  }

  return (
    <Panel bodyClassName="p-5 sm:p-6">
      <form onSubmit={submit} className="space-y-5" noValidate>
        <Field label="From">
          <AccountSelect accounts={accounts} value={fromId} onChange={setFromId} />
        </Field>

        <Field
          label="To account number"
          error={touched && check.state === "idle" ? "Enter the recipient's account number" : undefined}
        >
          <Input
            value={numberInput}
            onChange={(event) => setNumberInput(event.target.value)}
            placeholder="CL00 0000 0000 0000 0000"
            className="font-mono"
            autoComplete="off"
            spellCheck={false}
          />
        </Field>
        <div className="-mt-3 min-h-4">
          <RecipientStatus check={check} />
        </div>
        {ownTargets.length > 0 && (
          <div className="-mt-2 flex flex-wrap items-center gap-2 text-xs text-muted">
            Your accounts:
            {ownTargets.map((account) => (
              <button
                key={account.id}
                type="button"
                onClick={() => setNumberInput(formatAccountNumber(account.accountNumber))}
                className="cursor-pointer rounded-sm border border-rule-strong bg-surface px-2 py-0.5 text-ink-soft transition-colors hover:border-brand hover:text-brand"
              >
                {account.name}
              </button>
            ))}
          </div>
        )}
        <ContactChips
          currency={from?.currency}
          onPick={(accountNumber) => setNumberInput(formatAccountNumber(accountNumber))}
        />

        <Field
          label="Amount"
          error={amountError}
          hint={from ? `${formatMoney(from.availableToday)} left to send today` : undefined}
        >
          <InputWithSuffix
            suffix={from?.currency ?? ""}
            inputMode="decimal"
            placeholder="0.00"
            value={amountInput}
            onChange={(event) => setAmountInput(event.target.value)}
          />
        </Field>

        <Field label="Reference" aside="Optional" hint="Shown to the recipient.">
          <Input
            value={description}
            onChange={(event) => setDescription(event.target.value)}
            maxLength={140}
            placeholder="e.g. Dinner on Friday"
          />
        </Field>

        <div className="flex justify-end border-t border-rule pt-5">
          <Button type="submit" size="lg">
            Review payment
          </Button>
        </div>
      </form>
    </Panel>
  );
}

function ReviewStep({
  draft,
  onBack,
  onDone,
}: {
  draft: Draft;
  onBack: () => void;
  onDone: (transaction: Transaction) => void;
}) {
  const queryClient = useQueryClient();
  const idempotency = useIdempotencyKey();
  const money = { amount: draft.amount, currency: draft.from.currency };

  const mutation = useMutation<Transaction, ApiError>({
    mutationFn: () => {
      const body = {
        sourceAccountId: draft.from.id,
        destinationAccountNumber: draft.recipient.accountNumber,
        amount: draft.amount,
        description: draft.description || undefined,
      };
      return unwrap(
        api.POST("/api/v1/transfers", {
          params: { header: { "Idempotency-Key": idempotency.keyFor(body) } },
          body,
        }),
      );
    },
    onSuccess: async (transaction) => {
      idempotency.reset();
      await invalidateMoney(queryClient);
      onDone(transaction);
    },
  });

  return (
    <Panel title="Check the details" bodyClassName="p-5 sm:p-6">
      <div className="mb-5">
        <p className="text-xs text-muted">You&apos;re sending</p>
        <Amount
          value={money}
          className="mt-0.5 block text-[2rem] leading-tight font-semibold tracking-tight"
        />
      </div>
      <DetailList
        items={[
          {
            label: "From",
            value: (
              <span className="flex flex-col items-end">
                {draft.from.name}
                <AccountNumber value={draft.from.accountNumber} className="text-xs text-muted" />
              </span>
            ),
          },
          {
            label: "To",
            value: (
              <span className="flex flex-col items-end">
                {draft.recipient.holderName}
                <AccountNumber value={draft.recipient.accountNumber} className="text-xs text-muted" />
              </span>
            ),
          },
          ...(draft.description ? [{ label: "Reference", value: draft.description }] : []),
          { label: "Arrives", value: "Instantly" },
          { label: "Fee", value: "None" },
        ]}
      />
      {mutation.error && (
        <div className="mt-5">
          <FormError error={mutation.error} />
        </div>
      )}
      <div className="mt-6 flex flex-col-reverse gap-2 border-t border-rule pt-5 sm:flex-row sm:justify-between">
        <Button variant="secondary" onClick={onBack} disabled={mutation.isPending}>
          Edit details
        </Button>
        <Button size="lg" onClick={() => mutation.mutate()} loading={mutation.isPending}>
          Send {formatMoney(money)}
        </Button>
      </div>
    </Panel>
  );
}

function SendResult({
  transaction,
  recipient,
  toOwnAccount,
  onAgain,
}: {
  transaction: Transaction;
  recipient: AccountLookup;
  toOwnAccount: boolean;
  onAgain: () => void;
}) {
  const held = transaction.status === "PENDING_REVIEW";
  return (
    <Panel bodyClassName="px-6 py-10 text-center">
      {held ? (
        <Clock3 className="mx-auto size-8 text-warning" aria-hidden="true" />
      ) : (
        <CheckCircle2 className="mx-auto size-8 text-credit" aria-hidden="true" />
      )}
      <h2 className="mt-4 text-lg font-semibold tracking-tight">{held ? "Payment on hold" : "Money sent"}</h2>
      <p className="mx-auto mt-1 max-w-sm text-sm text-muted">
        {held ? (
          <>
            <Amount value={transaction.amount} className="font-medium text-ink" /> is set aside while we run a
            routine check. It will be sent, or returned to you, shortly.
          </>
        ) : (
          <>
            <Amount value={transaction.amount} className="font-medium text-ink" /> is on its way to{" "}
            {transaction.destination.holderName ?? "the recipient"}. It arrives instantly.
          </>
        )}
      </p>
      <div className="mt-6 flex justify-center gap-2">
        <Button variant="secondary" onClick={onAgain}>
          Send another
        </Button>
        {transaction.source.accountId && (
          <Button asChild>
            <Link href={`/accounts/${transaction.source.accountId}`}>View account</Link>
          </Button>
        )}
      </div>
      {!toOwnAccount && (
        <SaveContactPrompt accountNumber={recipient.accountNumber} holderName={recipient.holderName} />
      )}
    </Panel>
  );
}
