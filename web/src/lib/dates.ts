import { addDays, endOfMonth, format, startOfMonth, startOfYear, subDays, subMonths } from "date-fns";

/** Today as YYYY-MM-DD in the user's own time zone, for date inputs. */
export function todayIso(): string {
  return format(new Date(), "yyyy-MM-dd");
}

export function isoDate(date: Date): string {
  return format(date, "yyyy-MM-dd");
}

export function tomorrowIso(): string {
  return isoDate(addDays(new Date(), 1));
}

export type PeriodPreset = "this-month" | "last-month" | "last-90" | "this-year" | "custom";

/** Date ranges offered on the statements page. Both ends are included. */
export function presetRange(
  preset: Exclude<PeriodPreset, "custom">,
  now = new Date(),
): { from: string; to: string } {
  switch (preset) {
    case "this-month":
      return { from: isoDate(startOfMonth(now)), to: isoDate(now) };
    case "last-month": {
      const last = subMonths(now, 1);
      return { from: isoDate(startOfMonth(last)), to: isoDate(endOfMonth(last)) };
    }
    case "last-90":
      return { from: isoDate(subDays(now, 89)), to: isoDate(now) };
    case "this-year":
      return { from: isoDate(startOfYear(now)), to: isoDate(now) };
  }
}
