"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Check, Copy, Link2, Share2 } from "lucide-react";
import Link from "next/link";
import { useState, useSyncExternalStore, type FormEvent } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Amount } from "@/components/money";
import { EmptyState, ErrorState, FormError, RowsSkeleton } from "@/components/states";
import { Badge, type BadgeTone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Field } from "@/components/ui/field";
import { Input, InputWithSuffix } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Account, PaymentRequest, PaymentRequestStatus } from "@/lib/api/types";
import { formatDate, formatMoney } from "@/lib/format";
import { normalizeAmount } from "@/lib/money";
import { keys, useAccounts, usePaymentRequests } from "@/lib/queries";
import { AccountSelect } from "./account-select";

const STATUS: Record<PaymentRequestStatus, { label: string; tone: BadgeTone }> = {
  OPEN: { label: "Waiting", tone: "brand" },
  PAID: { label: "Paid", tone: "positive" },
  CANCELLED: { label: "Cancelled", tone: "neutral" },
  EXPIRED: { label: "Expired", tone: "neutral" },
};

// The page origin only exists in the browser; on the server the link is shown without it.
const noSubscription = () => () => {};
function useOrigin() {
  return useSyncExternalStore(
    noSubscription,
    () => window.location.origin,
    () => "",
  );
}

function payLink(origin: string, code: string) {
  return `${origin}/pay/${code}`;
}

/** "Request money": create a link someone else can pay, and keep track of the links you made. */
export function RequestsView() {
  const accounts = useAccounts();
  const [created, setCreated] = useState<PaymentRequest | null>(null);
  const [formKey, setFormKey] = useState(0);
  const activeAccounts = (accounts.data ?? []).filter((account) => account.status === "ACTIVE");

  return (
    <>
      <PageHeader
        title="Request money"
        description="Create a link that asks for a set amount. Anyone with a CoreLedger account can pay it in one step."
      />
      <div className="grid max-w-xl items-start gap-6 xl:max-w-none xl:grid-cols-[minmax(0,28rem)_minmax(0,1fr)]">
        <div>
          {accounts.isPending ? (
            <Skeleton className="h-80 rounded-lg" />
          ) : accounts.isError ? (
            <Panel>
              <ErrorState error={accounts.error} onRetry={() => accounts.refetch()} />
            </Panel>
          ) : activeAccounts.length === 0 ? (
            <Panel>
              <EmptyState
                title="No account can receive money"
                description="You need an active account to ask for money."
                action={
                  <Button asChild variant="secondary">
                    <Link href="/dashboard">Go to overview</Link>
                  </Button>
                }
              />
            </Panel>
          ) : created ? (
            <CreatedLink
              request={created}
              onAnother={() => {
                setCreated(null);
                setFormKey((key) => key + 1);
              }}
            />
          ) : (
            <CreateForm key={formKey} accounts={activeAccounts} onCreated={setCreated} />
          )}
        </div>
        <RequestList />
      </div>
    </>
  );
}

function CreateForm({
  accounts,
  onCreated,
}: {
  accounts: Account[];
  onCreated: (request: PaymentRequest) => void;
}) {
  const queryClient = useQueryClient();
  const [accountId, setAccountId] = useState(accounts[0]?.id ?? "");
  const [amountInput, setAmountInput] = useState("");
  const [note, setNote] = useState("");
  const [touched, setTouched] = useState(false);
  const account = accounts.find((candidate) => candidate.id === accountId);
  const amount = normalizeAmount(amountInput);

  const create = useMutation<PaymentRequest, ApiError>({
    mutationFn: () =>
      unwrap(
        api.POST("/api/v1/payment-requests", {
          body: { accountId, amount: amount!, note: note.trim() || undefined },
        }),
      ),
    onSuccess: async (request) => {
      await queryClient.invalidateQueries({ queryKey: keys.paymentRequests });
      onCreated(request);
    },
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (!account || !amount) return;
    create.mutate();
  }

  return (
    <Panel bodyClassName="p-5 sm:p-6">
      <form onSubmit={submit} className="space-y-5" noValidate>
        <Field label="Pay into">
          <AccountSelect accounts={accounts} value={accountId} onChange={setAccountId} />
        </Field>
        <Field
          label="Amount"
          error={
            (touched && !amount ? "Enter an amount, for example 20.00" : undefined) ??
            create.error?.fieldMessage("amount")
          }
        >
          <InputWithSuffix
            suffix={account?.currency ?? ""}
            inputMode="decimal"
            placeholder="0.00"
            value={amountInput}
            onChange={(event) => setAmountInput(event.target.value)}
          />
        </Field>
        <Field label="What it's for" aside="Optional" hint="Shown to the person paying.">
          <Input
            value={note}
            onChange={(event) => setNote(event.target.value)}
            maxLength={140}
            placeholder="e.g. Concert tickets"
          />
        </Field>
        {create.error && !create.error.fieldMessage("amount") && <FormError error={create.error} />}
        <div className="flex justify-end border-t border-rule pt-5">
          <Button type="submit" size="lg" loading={create.isPending}>
            <Link2 />
            Create link
          </Button>
        </div>
      </form>
    </Panel>
  );
}

function CreatedLink({ request, onAnother }: { request: PaymentRequest; onAnother: () => void }) {
  const origin = useOrigin();
  const link = payLink(origin, request.code);
  const canShare = useSyncExternalStore(
    noSubscription,
    () => typeof navigator.share === "function",
    () => false,
  );

  return (
    <Panel bodyClassName="p-5 sm:p-6">
      <p className="text-xs text-muted">Your link asks for</p>
      <Amount
        value={request.amount}
        className="mt-0.5 block text-[2rem] leading-tight font-semibold tracking-tight"
      />
      {request.note && <p className="mt-1 text-sm text-ink-soft">{request.note}</p>}
      <div className="mt-5 flex items-center gap-2 rounded-md border border-rule bg-canvas px-3 py-2">
        <span className="min-w-0 flex-1 truncate font-mono text-[0.8125rem] text-ink-soft">{link}</span>
        <CopyButton text={link} />
      </div>
      <p className="mt-2 text-xs text-muted">
        Send it by message or email. It can be paid once and stops working on {formatDate(request.expiresAt)}.
      </p>
      <div className="mt-6 flex flex-col-reverse gap-2 border-t border-rule pt-5 sm:flex-row sm:justify-between">
        <Button variant="secondary" onClick={onAnother}>
          Request more money
        </Button>
        {canShare && (
          <Button
            onClick={() =>
              navigator
                .share({ title: "CoreLedger payment request", text: request.note ?? undefined, url: link })
                .catch(() => {
                  // The person closed the share sheet; nothing to do.
                })
            }
          >
            <Share2 />
            Share link
          </Button>
        )}
      </div>
    </Panel>
  );
}

function CopyButton({ text, label = "Copy" }: { text: string; label?: string }) {
  const [copied, setCopied] = useState(false);
  return (
    <Button
      variant="secondary"
      size="sm"
      onClick={async () => {
        await navigator.clipboard.writeText(text);
        setCopied(true);
        setTimeout(() => setCopied(false), 2000);
      }}
    >
      {copied ? <Check /> : <Copy />}
      {copied ? "Copied" : label}
    </Button>
  );
}

function RequestList() {
  const requests = usePaymentRequests();
  const origin = useOrigin();
  const queryClient = useQueryClient();
  const cancel = useMutation<PaymentRequest, ApiError, string>({
    mutationFn: (id) =>
      unwrap(api.POST("/api/v1/payment-requests/{id}/cancel", { params: { path: { id } } })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.paymentRequests }),
  });

  return (
    <Panel title="Your requests">
      {requests.isPending ? (
        <RowsSkeleton rows={3} />
      ) : requests.isError ? (
        <ErrorState error={requests.error} onRetry={() => requests.refetch()} />
      ) : requests.data.length === 0 ? (
        <EmptyState
          title="No requests yet"
          description="Links you create show up here, with who paid them."
        />
      ) : (
        <ul className="divide-y divide-rule">
          {requests.data.map((request) => {
            const status = STATUS[request.status];
            return (
              <li key={request.id} className="flex flex-wrap items-center gap-x-4 gap-y-2 px-5 py-3.5">
                <div className="min-w-0 flex-1">
                  <p className="flex items-center gap-2 text-sm font-medium text-ink">
                    {formatMoney(request.amount)}
                    <Badge tone={status.tone}>{status.label}</Badge>
                  </p>
                  <p className="truncate text-xs text-muted">
                    {request.note ? `${request.note} · ` : ""}
                    {request.status === "PAID" && request.paidByName
                      ? `Paid by ${request.paidByName}`
                      : request.status === "OPEN"
                        ? `Into ${request.accountName} · open until ${formatDate(request.expiresAt)}`
                        : `Created ${formatDate(request.createdAt)}`}
                  </p>
                </div>
                {request.status === "OPEN" && (
                  <div className="flex gap-2">
                    <CopyButton text={payLink(origin, request.code)} label="Copy link" />
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => cancel.mutate(request.id)}
                      loading={cancel.isPending && cancel.variables === request.id}
                    >
                      Cancel
                    </Button>
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {cancel.error && (
        <div className="border-t border-rule px-5 py-3">
          <FormError error={cancel.error} />
        </div>
      )}
    </Panel>
  );
}
