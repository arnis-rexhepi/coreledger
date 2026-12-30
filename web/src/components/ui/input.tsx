import type { ComponentProps, ReactNode } from "react";
import { cn } from "@/lib/utils";

const fieldBase =
  "w-full rounded-md border border-rule-strong bg-surface text-ink shadow-card transition-colors placeholder:text-faint hover:border-faint focus-visible:border-brand focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring disabled:cursor-not-allowed disabled:bg-sunken disabled:text-muted aria-invalid:border-danger aria-invalid:focus-visible:ring-danger/25";

export function Input({ className, ...props }: ComponentProps<"input">) {
  return <input className={cn(fieldBase, "h-9 px-3", className)} {...props} />;
}

/** An input with a fixed text on the right, e.g. the currency code next to an amount. */
export function InputWithSuffix({
  suffix,
  className,
  ...props
}: ComponentProps<"input"> & { suffix: ReactNode }) {
  return (
    <div className="relative">
      <Input className={cn("pr-14", className)} {...props} />
      <span className="pointer-events-none absolute inset-y-0 right-3 flex items-center text-[0.8125rem] font-medium text-muted">
        {suffix}
      </span>
    </div>
  );
}

export function Textarea({ className, ...props }: ComponentProps<"textarea">) {
  return <textarea className={cn(fieldBase, "min-h-20 px-3 py-2", className)} {...props} />;
}

/** A native select, styled to match the inputs. Native keeps keyboard and mobile behaviour right. */
export function Select({ className, children, ...props }: ComponentProps<"select">) {
  return (
    <div className="relative">
      <select className={cn(fieldBase, "h-9 appearance-none pr-9 pl-3", className)} {...props}>
        {children}
      </select>
      <svg
        className="pointer-events-none absolute top-1/2 right-3 size-3.5 -translate-y-1/2 text-muted"
        viewBox="0 0 16 16"
        fill="none"
        aria-hidden="true"
      >
        <path
          d="m4 6 4 4 4-4"
          stroke="currentColor"
          strokeWidth="1.5"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    </div>
  );
}
