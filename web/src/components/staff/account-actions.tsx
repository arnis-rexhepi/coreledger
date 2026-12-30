"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Ban, Gauge, Lock, MoreHorizontal, Unlock } from "lucide-react";
import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import { FormError } from "@/components/states";
import { useSessionUser } from "@/components/app/session-context";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter } from "@/components/ui/dialog";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { Field } from "@/components/ui/field";
import { InputWithSuffix, Textarea } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Account } from "@/lib/api/types";
import { formatMoney } from "@/lib/format";
import { normalizeAmount } from "@/lib/money";
import { canChangeAccounts } from "@/lib/roles";

type Action = "freeze" | "unfreeze" | "close" | "limit";

const STATUS_COPY = {
  freeze: {
    title: "Freeze account",
    description: "The customer can still receive money but can't send or withdraw.",
    button: "Freeze account",
    done: "Account frozen",
  },
  unfreeze: {
    title: "Unfreeze account",
    description: "The customer can use the account normally again.",
    button: "Unfreeze account",
    done: "Account unfrozen",
  },
  close: {
    title: "Close account",
    description: "Only possible when the balance is zero and nothing is pending. This can't be undone.",
    button: "Close account",
    done: "Account closed",
  },
} as const;

/** Staff actions on one customer account: freeze, unfreeze, close and change the daily limit. */
export function AccountActions({
  account,
  onChanged,
}: {
  account: Account;
  onChanged: () => Promise<unknown>;
}) {
  const [action, setAction] = useState<Action | null>(null);
  const { role } = useSessionUser();
  // Operators can look but not change accounts; the API refuses it for them as well.
  if (account.status === "CLOSED" || !canChangeAccounts(role)) return null;

  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="ghost" size="icon" aria-label={`Actions for ${account.name}`}>
            <MoreHorizontal />
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end">
          {account.status === "ACTIVE" ? (
            <DropdownMenuItem onSelect={() => setAction("freeze")}>
              <Lock /> Freeze
            </DropdownMenuItem>
          ) : (
            <DropdownMenuItem onSelect={() => setAction("unfreeze")}>
              <Unlock /> Unfreeze
            </DropdownMenuItem>
          )}
          <DropdownMenuItem onSelect={() => setAction("limit")}>
            <Gauge /> Change daily limit
          </DropdownMenuItem>
          <DropdownMenuSeparator />
          <DropdownMenuItem tone="danger" onSelect={() => setAction("close")}>
            <Ban /> Close account
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>

      {action === "limit" ? (
        <LimitDialog account={account} onClose={() => setAction(null)} onChanged={onChanged} />
      ) : action ? (
        <StatusDialog
          account={account}
          action={action}
          onClose={() => setAction(null)}
          onChanged={onChanged}
        />
      ) : null}
    </>
  );
}

function StatusDialog({
  account,
  action,
  onClose,
  onChanged,
}: {
  account: Account;
  action: "freeze" | "unfreeze" | "close";
  onClose: () => void;
  onChanged: () => Promise<unknown>;
}) {
  const copy = STATUS_COPY[action];
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);
  const queryClient = useQueryClient();

  const mutation = useMutation<Account, ApiError>({
    mutationFn: () => {
      const params = { path: { id: account.id } };
      const body = { reason: reason.trim() };
      if (action === "freeze")
        return unwrap(api.POST("/api/v1/admin/accounts/{id}/freeze", { params, body }));
      if (action === "unfreeze")
        return unwrap(api.POST("/api/v1/admin/accounts/{id}/unfreeze", { params, body }));
      return unwrap(api.POST("/api/v1/admin/accounts/{id}/close", { params, body }));
    },
    onSuccess: async () => {
      await Promise.all([onChanged(), queryClient.invalidateQueries({ queryKey: ["admin", "overview"] })]);
      toast.success(copy.done, { description: account.name });
      onClose();
    },
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (reason.trim()) mutation.mutate();
  }

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent title={copy.title} description={copy.description}>
        <form onSubmit={submit} noValidate>
          <p className="mb-4 text-[0.8125rem]">
            <span className="font-medium">{account.name}</span>
            <span className="text-muted"> · balance {formatMoney(account.balance)}</span>
          </p>
          <Field
            label="Reason"
            hint="Recorded in the audit log and shown to the customer."
            error={
              mutation.error?.fieldMessage("reason") ??
              (touched && !reason.trim() ? "Give a reason" : undefined)
            }
          >
            <Textarea
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              maxLength={300}
              autoFocus
            />
          </Field>
          {mutation.error && !mutation.error.fieldMessage("reason") && (
            <div className="mt-4">
              <FormError error={mutation.error} />
            </div>
          )}
          <DialogFooter>
            <DialogClose asChild>
              <Button type="button" variant="secondary">
                Cancel
              </Button>
            </DialogClose>
            <Button
              type="submit"
              variant={action === "unfreeze" ? "primary" : "danger"}
              loading={mutation.isPending}
            >
              {copy.button}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function LimitDialog({
  account,
  onClose,
  onChanged,
}: {
  account: Account;
  onClose: () => void;
  onChanged: () => Promise<unknown>;
}) {
  const [input, setInput] = useState(account.dailyLimit.amount);
  const amount = normalizeAmount(input);

  const mutation = useMutation<Account, ApiError>({
    mutationFn: () =>
      unwrap(
        api.PUT("/api/v1/admin/accounts/{id}/daily-limit", {
          params: { path: { id: account.id } },
          body: { amount: amount! },
        }),
      ),
    onSuccess: async (updated) => {
      await onChanged();
      toast.success("Daily limit updated", {
        description: `${updated.name}: ${formatMoney(updated.dailyLimit)}`,
      });
      onClose();
    },
  });

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent
        title="Change daily limit"
        description="The most this account can send or withdraw in one banking day."
        size="sm"
      >
        <form
          onSubmit={(event) => {
            event.preventDefault();
            if (amount) mutation.mutate();
          }}
          noValidate
        >
          <Field
            label="New limit"
            hint={`Currently ${formatMoney(account.dailyLimit)}`}
            error={
              mutation.error?.fieldMessage("amount") ??
              (input && !amount ? "Enter a valid amount" : undefined)
            }
          >
            <InputWithSuffix
              suffix={account.currency}
              inputMode="decimal"
              value={input}
              onChange={(event) => setInput(event.target.value)}
              autoFocus
            />
          </Field>
          {mutation.error && !mutation.error.fieldMessage("amount") && (
            <div className="mt-4">
              <FormError error={mutation.error} />
            </div>
          )}
          <DialogFooter>
            <DialogClose asChild>
              <Button type="button" variant="secondary">
                Cancel
              </Button>
            </DialogClose>
            <Button type="submit" loading={mutation.isPending} disabled={!amount}>
              Save limit
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
