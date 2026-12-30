"use client";

import { Select } from "@/components/ui/input";
import type { Account } from "@/lib/api/types";
import { formatMoney } from "@/lib/format";

/** Picks one of the customer's accounts, showing its balance in the option text. */
export function AccountSelect({
  accounts,
  value,
  onChange,
  placeholder = "Choose an account",
  ...props
}: {
  accounts: Account[];
  value: string;
  onChange: (id: string) => void;
  placeholder?: string;
  id?: string;
  "aria-describedby"?: string;
  "aria-invalid"?: boolean;
}) {
  return (
    <Select value={value} onChange={(event) => onChange(event.target.value)} {...props}>
      {!value && (
        <option value="" disabled>
          {placeholder}
        </option>
      )}
      {accounts.map((account) => (
        <option key={account.id} value={account.id}>
          {account.name} · {formatMoney(account.balance)}
        </option>
      ))}
    </Select>
  );
}
