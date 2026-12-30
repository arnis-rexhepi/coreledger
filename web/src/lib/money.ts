/**
 * Helpers for amounts typed by the user. Everything is done on strings and BigInt minor units
 * (cents), never on floating-point numbers, so 0.1 + 0.2 is exactly 0.30 here too.
 */

const AMOUNT_PATTERN = /^\d{1,12}(\.\d{1,2})?$/;

/**
 * Cleans up what the user typed ("1,250.5" or " 1250.50 ") into the API format ("1250.50").
 * Returns null when it isn't a valid positive amount with at most two decimals.
 */
export function normalizeAmount(input: string): string | null {
  const cleaned = input.replace(/[\s,]/g, "");
  if (!AMOUNT_PATTERN.test(cleaned)) return null;
  const [whole = "0", fraction = ""] = cleaned.split(".");
  const normalized = `${BigInt(whole).toString()}.${fraction.padEnd(2, "0")}`;
  return toMinor(normalized) > 0n ? normalized : null;
}

/** "12.34" → 1234n. Accepts a leading minus sign. */
export function toMinor(amount: string): bigint {
  const negative = amount.startsWith("-");
  const [whole = "0", fraction = ""] = amount.replace(/^[-+]/, "").split(".");
  const minor = BigInt(whole) * 100n + BigInt(fraction.padEnd(2, "0").slice(0, 2) || "0");
  return negative ? -minor : minor;
}

/** 1234n → "12.34". */
export function fromMinor(minor: bigint): string {
  const negative = minor < 0n;
  const absolute = negative ? -minor : minor;
  const whole = absolute / 100n;
  const fraction = (absolute % 100n).toString().padStart(2, "0");
  return `${negative ? "-" : ""}${whole}.${fraction}`;
}

/** Adds decimal strings exactly. */
export function sumAmounts(amounts: string[]): string {
  return fromMinor(amounts.reduce((total, amount) => total + toMinor(amount), 0n));
}

export function isNegative(amount: string): boolean {
  return toMinor(amount) < 0n;
}
