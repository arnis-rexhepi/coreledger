"use client";

import { useMutation } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import Link from "next/link";
import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import { DetailList, PageHeader, Panel } from "@/components/layout-parts";
import { AccountNumber, Amount } from "@/components/money";
import { EmptyState, ErrorState, FormError } from "@/components/states";
import { AccountStatusBadge } from "@/components/status";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter, DialogTrigger } from "@/components/ui/dialog";
import { Field } from "@/components/ui/field";
import { Input, Select } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import { api, unwrap } from "@/lib/api/client";
import { ApiError } from "@/lib/api/errors";
import type { Account } from "@/lib/api/types";
import { formatDate } from "@/lib/format";
import { useAdminCustomer, useCurrencies } from "@/lib/queries";
import { AccountActions } from "./account-actions";
import { useSessionUser } from "@/components/app/session-context";
import { canChangeAccounts } from "@/lib/roles";

function OpenAccountForCustomer({
  customerId,
  onDone,
}: {
  customerId: string;
  onDone: () => Promise<unknown>;
}) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState("");
  const [currency, setCurrency] = useState("EUR");
  const currencies = useCurrencies();

  const mutation = useMutation<Account, ApiError>({
    mutationFn: () =>
      unwrap(
        api.POST("/api/v1/admin/customers/{id}/accounts", {
          params: { path: { id: customerId } },
          body: { name: name.trim(), currency },
        }),
      ),
    onSuccess: async (account) => {
      await onDone();
      toast.success("Account opened", { description: `${account.name} · ${account.currency}` });
      setOpen(false);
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
        <Button variant="secondary">
          <Plus />
          Open account
        </Button>
      </DialogTrigger>
      <DialogContent title="Open an account for this customer">
        <form onSubmit={submit} className="space-y-4">
          <Field label="Account name" error={mutation.error?.fieldMessage("name")}>
            <Input value={name} onChange={(event) => setName(event.target.value)} maxLength={60} autoFocus />
          </Field>
          <Field label="Currency">
            <Select value={currency} onChange={(event) => setCurrency(event.target.value)}>
              {(currencies.data ?? []).map((item) => (
                <option key={item.code} value={item.code}>
                  {item.code} · {item.name}
                </option>
              ))}
            </Select>
          </Field>
          {mutation.error && !mutation.error.fieldMessage("name") && <FormError error={mutation.error} />}
          <DialogFooter>
            <DialogClose asChild>
              <Button type="button" variant="secondary">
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

/** One customer: their profile, all their accounts, and the staff actions on them. */
export function CustomerView({ id }: { id: string }) {
  const customer = useAdminCustomer(id);
  const user = useSessionUser();

  if (customer.isPending) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-14 w-64" />
        <Skeleton className="h-48 rounded-lg" />
      </div>
    );
  }
  if (customer.isError) {
    const notFound = customer.error instanceof ApiError && customer.error.status === 404;
    return (
      <Panel>
        {notFound ? (
          <EmptyState
            title="Customer not found"
            action={
              <Button asChild variant="secondary">
                <Link href="/staff/customers">Back to customers</Link>
              </Button>
            }
          />
        ) : (
          <ErrorState error={customer.error} onRetry={() => customer.refetch()} />
        )}
      </Panel>
    );
  }

  const { customer: profile, accounts } = customer.data;
  const refresh = () => customer.refetch();

  return (
    <>
      <PageHeader
        eyebrow={
          <Link href="/staff/customers" className="hover:text-ink">
            Customers
          </Link>
        }
        title={profile.fullName}
        description={profile.email}
        actions={
          <>
            <Button asChild variant="secondary">
              <Link href={`/staff/audit?targetId=${profile.id}`}>Audit trail</Link>
            </Button>
            {canChangeAccounts(user.role) && (
              <OpenAccountForCustomer customerId={profile.id} onDone={refresh} />
            )}
          </>
        }
      />

      <div className="grid gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,1fr)]">
        <Panel title="Accounts">
          {accounts.length === 0 ? (
            <EmptyState title="No accounts" description="Open one for the customer with the button above." />
          ) : (
            <Table>
              <THead>
                <TR>
                  <TH>Account</TH>
                  <TH className="text-right">Balance</TH>
                  <TH className="hidden text-right md:table-cell">Daily limit</TH>
                  <TH>Status</TH>
                  <TH>
                    <span className="sr-only">Actions</span>
                  </TH>
                </TR>
              </THead>
              <TBody>
                {accounts.map((account) => (
                  <TR key={account.id}>
                    <TD>
                      <span className="block font-medium">{account.name}</span>
                      <AccountNumber value={account.accountNumber} className="text-xs text-muted" />
                      {account.statusReason && account.status !== "ACTIVE" && (
                        <span className="mt-0.5 block text-xs text-muted">“{account.statusReason}”</span>
                      )}
                    </TD>
                    <TD className="text-right">
                      <Amount value={account.balance} className="font-medium" />
                    </TD>
                    <TD className="hidden text-right text-muted md:table-cell">
                      <Amount value={account.dailyLimit} />
                    </TD>
                    <TD>
                      <AccountStatusBadge status={account.status} />
                    </TD>
                    <TD className="w-10 text-right">
                      <AccountActions account={account} onChanged={refresh} />
                    </TD>
                  </TR>
                ))}
              </TBody>
            </Table>
          )}
        </Panel>

        <Panel title="Profile" bodyClassName="px-5 py-2">
          <DetailList
            items={[
              { label: "Customer since", value: formatDate(profile.createdAt) },
              { label: "Accounts", value: accounts.length },
              { label: "Role", value: profile.role === "ADMIN" ? "Staff" : "Customer" },
              {
                label: "Customer ID",
                value: <span className="font-mono text-xs break-all">{profile.id}</span>,
              },
            ]}
          />
        </Panel>
      </div>
    </>
  );
}
