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

const countFormatter = new Intl.NumberFormat(LOCALE);
const compactFormatter = new Intl.NumberFormat(LOCALE, { notation: "compact", maximumFractionDigits: 1 });

/** A whole number with thousands separators, e.g. "1,234". */
export function formatCount(value: number): string {
  return countFormatter.format(value);
}

/** A short number for chart labels, e.g. "7.5K". */
export function formatCompact(value: number): string {
  return compactFormatter.format(value);
}

/** The sign for a currency, e.g. "€" for EUR, or the code itself where there is none (CHF). */
export function currencySymbol(currency: string): string {
  const parts = currencyFormatter(currency, false).formatToParts(0);
  return parts.find((part) => part.type === "currency")?.value ?? currency;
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

/** Up to two initials for an avatar, e.g. "AL" for Ana Lopez. */
export function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join("");
}
