import type { Money as MoneyValue } from "@/lib/api/types";
import { formatAccountNumber, formatMoney } from "@/lib/format";
import { isNegative, toMinor } from "@/lib/money";
import { cn } from "@/lib/utils";

/**
 * An amount of money. With `signed`, incoming money shows a "+" in green and outgoing money a
 * minus sign in the normal text colour, the way bank statements read.
 */
export function Amount({
  value,
  signed = false,
  className,
}: {
  value: MoneyValue;
  signed?: boolean;
  className?: string;
}) {
  const positive = signed && toMinor(value.amount) > 0n;
  return (
    <span
      className={cn(
        "figures whitespace-nowrap",
        positive && "text-credit",
        signed && isNegative(value.amount) && "text-ink",
        className,
      )}
    >
      {formatMoney(value, { signed })}
    </span>
  );
}

/** An account number in groups of four, in the monospace font. */
export function AccountNumber({ value, className }: { value: string; className?: string }) {
  return (
    <span className={cn("font-mono text-[0.8125rem] tracking-tight whitespace-nowrap", className)}>
      {formatAccountNumber(value)}
    </span>
  );
}
