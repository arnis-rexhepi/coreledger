import { format, formatDistanceToNowStrict, isToday, isYesterday, parseISO } from "date-fns";
import type { Money } from "@/lib/api/types";

// One fixed locale, so the server and the browser always render the same text.
const LOCALE = "en-US";

const formatters = new Map<string, Intl.NumberFormat>();

function currencyFormatter(currency: string, signed: boolean): Intl.NumberFormat {
  const key = `${currency}:${signed}`;
  let formatter = formatters.get(key);
  if (!formatter) {
    formatter = new Intl.NumberFormat(LOCALE, {
      style: "currency",
      currency,
      currencyDisplay: "symbol",
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
      signDisplay: signed ? "exceptZero" : "auto",
    });
    formatters.set(key, formatter);
  }
  return formatter;
}

/**
 * Formats an API amount such as "1234.50" EUR as "€1,234.50". The amount is passed to Intl as a
 * string, so it is never turned into a floating-point number on the way.
 */
export function formatMoney(money: Money, options: { signed?: boolean } = {}): string {
  return currencyFormatter(money.currency, options.signed ?? false).format(
    money.amount as Intl.StringNumericLiteral,
  );
}

/** Formats a plain amount with grouping but no currency sign, e.g. "1,234.50". */
export function formatAmount(amount: string): string {
  return new Intl.NumberFormat(LOCALE, { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(
    amount as Intl.StringNumericLiteral,
  );
}

/** Shows an account number in groups of four, the way it is printed on cards and statements. */
export function formatAccountNumber(accountNumber: string): string {
  return accountNumber
    .replace(/\s+/g, "")
    .replace(/(.{4})/g, "$1 ")
    .trim();
}

/** Removes spaces from a typed or pasted account number. */
export function compactAccountNumber(input: string): string {
  return input.replace(/\s+/g, "").toUpperCase();
}

export function formatDate(iso: string): string {
  return format(parseISO(iso), "d MMM yyyy");
}

export function formatDateTime(iso: string): string {
  return format(parseISO(iso), "d MMM yyyy, HH:mm");
}

export function formatTime(iso: string): string {
  return format(parseISO(iso), "HH:mm");
}

/** "Today", "Yesterday" or a date, for grouping activity by day. */
export function formatDayLabel(iso: string): string {
  const date = parseISO(iso);
  if (isToday(date)) return "Today";
  if (isYesterday(date)) return "Yesterday";
  return format(date, "EEEE, d MMMM yyyy");
}

export function formatRelative(iso: string): string {
  return `${formatDistanceToNowStrict(parseISO(iso))} ago`;
}

const TITLE_EXCEPTIONS: Record<string, string> = { FX: "FX" };

/** Turns an enum value like "PENDING_REVIEW" into "Pending review". */
export function humanize(value: string): string {
  if (TITLE_EXCEPTIONS[value]) return TITLE_EXCEPTIONS[value];
  const words = value.toLowerCase().split("_");
  return words
    .map((word, index) => (index === 0 ? word.charAt(0).toUpperCase() + word.slice(1) : word))
    .join(" ");
}
