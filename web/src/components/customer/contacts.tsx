"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Check, Trash2, UserPlus } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Panel } from "@/components/layout-parts";
import { AccountNumber } from "@/components/money";
import { ErrorState, FormError, RowsSkeleton } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Payee } from "@/lib/api/types";
import { formatAccountNumber } from "@/lib/format";
import { keys, usePayees, useRecentRecipients } from "@/lib/queries";

const CHIP =
  "cursor-pointer rounded-sm border border-rule-strong bg-surface px-2 py-0.5 text-ink-soft transition-colors hover:border-brand hover:text-brand";

/**
 * Quick picks under the account number field: saved contacts first, then people paid recently.
 * Only people with an account in the sending currency are offered.
 */
export function ContactChips({
  currency,
  onPick,
}: {
  currency?: string;
  onPick: (accountNumber: string) => void;
}) {
  const payees = usePayees();
  const recent = useRecentRecipients();
  const saved = (payees.data ?? []).filter((payee) => payee.currency === currency && payee.canReceive);
  const lately = (recent.data ?? []).filter((person) => person.currency === currency && person.canReceive);
  if (saved.length === 0 && lately.length === 0) return null;

  return (
    <div className="-mt-2 space-y-1.5 text-xs text-muted">
      {saved.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          Contacts:
          {saved.map((payee) => (
            <button
              key={payee.id}
              type="button"
              className={CHIP}
              onClick={() => onPick(payee.accountNumber)}
              title={`${payee.holderName} · ${formatAccountNumber(payee.accountNumber)}`}
            >
              {payee.nickname}
            </button>
          ))}
        </div>
      )}
      {lately.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          Paid recently:
          {lately.map((person) => (
            <button
              key={person.accountNumber}
              type="button"
              className={CHIP}
              onClick={() => onPick(person.accountNumber)}
              title={formatAccountNumber(person.accountNumber)}
            >
              {person.holderName}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

/** After paying someone new, offers to save them as a contact under a nickname. */
export function SaveContactPrompt({
  accountNumber,
  holderName,
}: {
  accountNumber: string;
  holderName: string;
}) {
  const queryClient = useQueryClient();
  const payees = usePayees();
  const [nickname, setNickname] = useState(holderName);
  const save = useMutation<Payee, ApiError>({
    mutationFn: () =>
      unwrap(api.POST("/api/v1/payees", { body: { accountNumber, nickname: nickname.trim() } })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.payees }),
  });

  if (payees.isPending || payees.isError) return null;
  const alreadySaved = payees.data.some((payee) => payee.accountNumber === accountNumber);
  if (alreadySaved && !save.isSuccess) return null;

  if (save.isSuccess) {
    return (
      <p className="mt-6 inline-flex items-center gap-1.5 text-sm text-credit">
        <Check className="size-4" aria-hidden="true" />
        Saved {save.data.nickname} to your contacts
      </p>
    );
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    if (nickname.trim()) save.mutate();
  }

  return (
    <form
      onSubmit={submit}
      className="mx-auto mt-6 max-w-sm rounded-md border border-rule bg-canvas p-3 text-left"
      aria-label="Save as a contact"
    >
      <label htmlFor="contact-nickname" className="text-xs font-medium text-ink-soft">
        Save {holderName} as a contact
      </label>
      <div className="mt-1.5 flex gap-2">
        <Input
          id="contact-nickname"
          value={nickname}
          onChange={(event) => setNickname(event.target.value)}
          maxLength={60}
          placeholder="Nickname"
        />
        <Button type="submit" variant="secondary" loading={save.isPending} disabled={!nickname.trim()}>
          <UserPlus />
          Save
        </Button>
      </div>
      {save.error && (
        <div className="mt-2">
          <FormError error={save.error} />
        </div>
      )}
    </form>
  );
}

/** The saved contacts list, with a button to remove each one. */
export function ContactsPanel() {
  const queryClient = useQueryClient();
  const payees = usePayees();
  const remove = useMutation<void, ApiError, string>({
    mutationFn: (id) => unwrap(api.DELETE("/api/v1/payees/{id}", { params: { path: { id } } })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["payees"] }),
  });

  return (
    <Panel title="Contacts" description="People you've saved after paying them.">
      {payees.isPending ? (
        <RowsSkeleton rows={3} />
      ) : payees.isError ? (
        <ErrorState error={payees.error} onRetry={() => payees.refetch()} />
      ) : payees.data.length === 0 ? (
        <p className="px-5 py-6 text-[0.8125rem] text-muted">
          No contacts yet. After you pay someone, you can save them here so next time is one click.
        </p>
      ) : (
        <ul className="divide-y divide-rule">
          {payees.data.map((payee) => (
            <li key={payee.id} className="flex items-center gap-3 px-5 py-3">
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-medium text-ink">{payee.nickname}</p>
                <p className="truncate text-xs text-muted">
                  {payee.holderName} · <AccountNumber value={payee.accountNumber} /> · {payee.currency}
                  {!payee.canReceive && " · can't receive money right now"}
                </p>
              </div>
              <Button
                variant="ghost"
                size="icon"
                aria-label={`Remove ${payee.nickname}`}
                onClick={() => remove.mutate(payee.id)}
                loading={remove.isPending && remove.variables === payee.id}
              >
                <Trash2 />
              </Button>
            </li>
          ))}
        </ul>
      )}
      {remove.error && (
        <div className="border-t border-rule px-5 py-3">
          <FormError error={remove.error} />
        </div>
      )}
    </Panel>
  );
}
