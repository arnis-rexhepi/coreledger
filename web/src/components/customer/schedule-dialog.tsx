"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import { FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter, DialogTrigger } from "@/components/ui/dialog";
import { Field } from "@/components/ui/field";
import { Input, InputWithSuffix, Select } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { Account, Frequency, ScheduledTransfer } from "@/lib/api/types";
import { todayIso } from "@/lib/dates";
import { compactAccountNumber, formatDate, formatMoney } from "@/lib/format";
import { normalizeAmount } from "@/lib/money";
import { keys, useAccountLookup } from "@/lib/queries";
import { useDebounced } from "@/lib/use-debounced";
import { AccountSelect } from "./account-select";
import { checkRecipient, RecipientStatus } from "./recipient-status";

const FREQUENCIES: { value: Frequency; label: string }[] = [
  { value: "ONCE", label: "Once, on the start date" },
  { value: "DAILY", label: "Every day" },
  { value: "WEEKLY", label: "Every week" },
  { value: "MONTHLY", label: "Every month" },
];

/** Creates a one-off future payment or a standing order. */
export function ScheduleDialog({ accounts }: { accounts: Account[] }) {
  const [open, setOpen] = useState(false);
  const [fromId, setFromId] = useState(accounts[0]?.id ?? "");
  const [numberInput, setNumberInput] = useState("");
  const [amountInput, setAmountInput] = useState("");
  const [description, setDescription] = useState("");
  const [frequency, setFrequency] = useState<Frequency>("MONTHLY");
  const [startDate, setStartDate] = useState(todayIso());
  const [endDate, setEndDate] = useState("");
  const [touched, setTouched] = useState(false);
  const queryClient = useQueryClient();

  const from = accounts.find((account) => account.id === fromId);
  const number = useDebounced(compactAccountNumber(numberInput), 350);
  const lookup = useAccountLookup(number);
  const check = checkRecipient({
    number,
    sourceNumber: from?.accountNumber,
    sourceCurrency: from?.currency,
    lookup,
  });
  const amount = normalizeAmount(amountInput);
  const endBeforeStart = Boolean(endDate && endDate < startDate);

  const mutation = useMutation<ScheduledTransfer, ApiError>({
    mutationFn: () =>
      unwrap(
        api.POST("/api/v1/scheduled-transfers", {
          body: {
            sourceAccountId: fromId,
            destinationAccountNumber: number,
            amount: amount!,
            description: description.trim() || undefined,
            frequency,
            startDate,
            endDate: frequency !== "ONCE" && endDate ? endDate : undefined,
          },
        }),
      ),
    onSuccess: async (schedule) => {
      await queryClient.invalidateQueries({ queryKey: keys.scheduled });
      toast.success("Payment scheduled", {
        description: `${formatMoney(schedule.amount)} · first on ${formatDate(schedule.startDate)}`,
      });
      setOpen(false);
    },
  });

  function reset() {
    setFromId(accounts[0]?.id ?? "");
    setNumberInput("");
    setAmountInput("");
    setDescription("");
    setFrequency("MONTHLY");
    setStartDate(todayIso());
    setEndDate("");
    setTouched(false);
    mutation.reset();
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (!amount || check.state !== "ok" || endBeforeStart || !startDate) return;
    mutation.mutate();
  }

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        setOpen(next);
        if (next) reset();
      }}
    >
      <DialogTrigger asChild>
        <Button disabled={accounts.length === 0}>
          <Plus />
          New scheduled payment
        </Button>
      </DialogTrigger>
      <DialogContent
        title="Schedule a payment"
        description="Runs automatically on the chosen dates, as long as there is enough money."
        size="lg"
      >
        <form onSubmit={submit} className="space-y-4" noValidate>
          <Field label="From">
            <AccountSelect accounts={accounts} value={fromId} onChange={setFromId} />
          </Field>
          <div className="space-y-1.5">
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
            <RecipientStatus check={check} />
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field
              label="Amount"
              error={
                mutation.error?.fieldMessage("amount") ?? (touched && !amount ? "Enter an amount" : undefined)
              }
            >
              <InputWithSuffix
                suffix={from?.currency ?? ""}
                inputMode="decimal"
                placeholder="0.00"
                value={amountInput}
                onChange={(event) => setAmountInput(event.target.value)}
              />
            </Field>
            <Field label="Repeat">
              <Select value={frequency} onChange={(event) => setFrequency(event.target.value as Frequency)}>
                {FREQUENCIES.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label={frequency === "ONCE" ? "Date" : "First payment"}>
              <Input
                type="date"
                value={startDate}
                min={todayIso()}
                onChange={(event) => setStartDate(event.target.value)}
              />
            </Field>
            {frequency !== "ONCE" && (
              <Field
                label="Last payment"
                aside="Optional"
                error={endBeforeStart ? "Must be on or after the first payment" : undefined}
              >
                <Input
                  type="date"
                  value={endDate}
                  min={startDate}
                  onChange={(event) => setEndDate(event.target.value)}
                />
              </Field>
            )}
          </div>
          <Field label="Reference" aside="Optional">
            <Input
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              placeholder="e.g. Rent"
              maxLength={140}
            />
          </Field>
          {mutation.error && !mutation.error.fieldMessage("amount") && <FormError error={mutation.error} />}
          <DialogFooter>
            <DialogClose asChild>
              <Button type="button" variant="secondary">
                Cancel
              </Button>
            </DialogClose>
            <Button type="submit" loading={mutation.isPending}>
              Schedule payment
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
