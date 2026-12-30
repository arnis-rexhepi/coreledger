import { cn } from "@/lib/utils";

/**
 * The CoreLedger mark: a C drawn as a ring around a solid centre, the core that every account and
 * payment runs through.
 */
export function LogoMark({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" className={cn("size-6 shrink-0", className)} aria-hidden="true">
      <rect width="24" height="24" rx="6" fill="var(--brand)" />
      <path
        d="M16.6 8.15A6 6 0 1 0 16.6 15.85"
        fill="none"
        stroke="var(--brand-ink)"
        strokeWidth="2.4"
        strokeLinecap="round"
      />
      <circle cx="12" cy="12" r="1.9" fill="var(--brand-ink)" />
    </svg>
  );
}

/** Mark plus name. Use tone="dark" on backgrounds that are always dark. */
export function Logo({ className, tone = "light" }: { className?: string; tone?: "light" | "dark" }) {
  return (
    <span className={cn("inline-flex items-center gap-2", className)}>
      <LogoMark />
      <span
        className={cn(
          "text-[0.9375rem] font-semibold tracking-tight",
          tone === "dark" ? "text-white" : "text-ink",
        )}
      >
        CoreLedger
      </span>
    </span>
  );
}
