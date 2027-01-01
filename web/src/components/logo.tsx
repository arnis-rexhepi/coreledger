import { MARK } from "@/lib/brand";
import { cn } from "@/lib/utils";

/**
 * The CoreLedger mark: a C drawn as a ring around a solid centre, the core that every account and
 * payment runs through.
 */
function LogoMark({ className, inverse = false }: { className?: string; inverse?: boolean }) {
  // The inverse mark is white with a cobalt ring, for cobalt backgrounds.
  const [tile, ring] = inverse ? ["#ffffff", "var(--cobalt)"] : ["var(--brand)", "var(--brand-ink)"];
  return (
    <svg viewBox="0 0 24 24" className={cn("size-6 shrink-0", className)} aria-hidden="true">
      <rect width="24" height="24" rx="7" fill={tile} />
      <path d={MARK.ring} fill="none" stroke={ring} strokeWidth={MARK.ringWidth} strokeLinecap="round" />
      <circle cx="12" cy="12" r={MARK.dotRadius} fill={ring} />
    </svg>
  );
}

/** Mark plus name. Use tone="dark" on backgrounds that are always dark, and "brand" on cobalt. */
export function Logo({
  className,
  tone = "light",
}: {
  className?: string;
  tone?: "light" | "dark" | "brand";
}) {
  return (
    <span className={cn("inline-flex items-center gap-2", className)}>
      <LogoMark inverse={tone === "brand"} />
      <span
        className={cn(
          "text-[1.0625rem] font-semibold tracking-[-0.02em]",
          tone === "light" ? "text-ink" : "text-white",
        )}
      >
        CoreLedger
      </span>
    </span>
  );
}
