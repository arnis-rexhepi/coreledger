"use client";

import { cn } from "@/lib/utils";

type Option<T extends string> = { value: T; label: string };

/** A compact set of mutually exclusive buttons, e.g. "30 days / 90 days" or "PDF / CSV". */
export function Segmented<T extends string>({
  options,
  value,
  onChange,
  label,
  className,
}: {
  options: Option<T>[];
  value: T;
  onChange: (value: T) => void;
  label: string;
  className?: string;
}) {
  return (
    <div
      role="radiogroup"
      aria-label={label}
      className={cn("inline-flex rounded-md border border-rule-strong bg-sunken p-0.5", className)}
    >
      {options.map((option) => {
        const selected = option.value === value;
        return (
          <button
            key={option.value}
            type="button"
            role="radio"
            aria-checked={selected}
            onClick={() => onChange(option.value)}
            className={cn(
              "h-7 cursor-pointer rounded-[5px] px-2.5 text-xs font-medium transition-colors",
              selected ? "bg-surface text-ink shadow-card ring-1 ring-rule" : "text-muted hover:text-ink",
            )}
          >
            {option.label}
          </button>
        );
      })}
    </div>
  );
}
