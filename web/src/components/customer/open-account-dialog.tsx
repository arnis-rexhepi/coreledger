"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import { FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter, DialogTrigger } from "@/components/ui/dialog";
import { Field } from "@/components/ui/field";
import { Input, Select } from "@/components/ui/input";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import { keys, useCurrencies } from "@/lib/queries";

/** Opens another account for the signed-in customer, in any supported currency. */
export function OpenAccountDialog({ variant = "secondary" }: { variant?: "primary" | "secondary" }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState("");
  const [currency, setCurrency] = useState("EUR");
  const currencies = useCurrencies();
  const queryClient = useQueryClient();
  const router = useRouter();

  const mutation = useMutation<Awaited<ReturnType<typeof openAccount>>, ApiError>({
    mutationFn: () => openAccount(name.trim(), currency),
    onSuccess: async (account) => {
      await queryClient.invalidateQueries({ queryKey: keys.accounts });
      toast.success(`${account.name} is open`, { description: `New ${account.currency} account` });
      setOpen(false);
      router.push(`/accounts/${account.id}`);
    },
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    if (name.trim()) mutation.mutate();
  }

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        setOpen(next);
        if (next) {
          setName("");
          mutation.reset();
        }
      }}
    >
      <DialogTrigger asChild>
        <Button variant={variant}>
          <Plus />
          Open account
        </Button>
      </DialogTrigger>
      <DialogContent title="Open a new account" description="Each account holds one currency.">
        <form onSubmit={submit} className="space-y-4">
          <Field
            label="Account name"
            hint="For example “Savings” or “Travel money”."
            error={mutation.error?.fieldMessage("name")}
          >
            <Input value={name} onChange={(event) => setName(event.target.value)} maxLength={60} autoFocus />
          </Field>
          <Field label="Currency">
            <Select value={currency} onChange={(event) => setCurrency(event.target.value)}>
              {(currencies.data ?? [{ code: "EUR", name: "Euro", minorUnits: 2 }]).map((item) => (
                <option key={item.code} value={item.code}>
                  {item.code} · {item.name}
                </option>
              ))}
            </Select>
          </Field>
          {mutation.error && !mutation.error.fieldMessage("name") && <FormError error={mutation.error} />}
          <DialogFooter>
            <DialogClose asChild>
              <Button variant="secondary" type="button">
                Cancel
              </Button>
            </DialogClose>
            <Button type="submit" loading={mutation.isPending} disabled={!name.trim()}>
              Open account
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function openAccount(name: string, currency: string) {
  return unwrap(api.POST("/api/v1/accounts", { body: { name, currency } }));
}
