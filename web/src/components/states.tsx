"use client";

import { AlertTriangle, CheckCircle2, Clock3, RotateCw, XCircle } from "lucide-react";
import type { ReactNode } from "react";
import { ApiError } from "@/lib/api/errors";
import { cn } from "@/lib/utils";
import { Button } from "./ui/button";
import { Skeleton } from "./ui/skeleton";

/** Shown when a list has nothing in it yet. Says why, and what to do next if there is something. */
export function EmptyState({
  title,
  description,
  action,
  icon,
  className,
}: {
  title: string;
  description?: ReactNode;
  action?: ReactNode;
  icon?: ReactNode;
  className?: string;
}) {
  return (
    <div className={cn("flex flex-col items-center px-6 py-12 text-center", className)}>
      {icon && <div className="mb-3 text-faint [&_svg]:size-6">{icon}</div>}
      <p className="text-sm font-medium text-ink">{title}</p>
      {description && <p className="mt-1 max-w-sm text-sm text-muted">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

/** Shown when loading failed, with the reason and a retry button. */
export function ErrorState({
  error,
  onRetry,
  className,
}: {
  error: unknown;
  onRetry?: () => void;
  className?: string;
}) {
  const message =
    error instanceof ApiError ? error.message : "Something went wrong while loading this. Please try again.";
  return (
    <div className={cn("flex flex-col items-center px-6 py-10 text-center", className)} role="alert">
      <AlertTriangle className="mb-3 size-5 text-warning" aria-hidden="true" />
      <p className="text-sm font-medium text-ink">Couldn&apos;t load this</p>
      <p className="mt-1 max-w-sm text-sm text-muted">{message}</p>
      {onRetry && (
        <Button variant="secondary" size="sm" className="mt-4" onClick={onRetry}>
          <RotateCw />
          Try again
        </Button>
      )}
    </div>
  );
}

/** Placeholder rows that match the height of real table rows, so the page doesn't jump. */
export function RowsSkeleton({ rows = 5, className }: { rows?: number; className?: string }) {
  return (
    <div className={cn("divide-y divide-rule", className)} aria-busy="true" aria-label="Loading">
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="flex h-12 items-center gap-4 px-5">
          <Skeleton className="h-3.5 w-24" />
          <Skeleton className="h-3.5 flex-1" />
          <Skeleton className="h-3.5 w-20" />
        </div>
      ))}
    </div>
  );
}

/** An inline message for form-level errors (e.g. "Insufficient funds"). */
export function FormError({ error }: { error: unknown }) {
  if (!error) return null;
  const message = error instanceof ApiError ? error.message : "Something went wrong. Please try again.";
  return (
    <div
      className="flex gap-2.5 rounded-md border border-danger/20 bg-danger-soft px-3 py-2.5 text-sm text-danger"
      role="alert"
    >
      <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <span>{message}</span>
    </div>
  );
}

/** A neutral or warning note inside a page or form. */
export function Notice({
  tone = "info",
  title,
  children,
  className,
}: {
  tone?: "info" | "warning";
  title?: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <div
      className={cn(
        "rounded-md border px-3.5 py-3 text-sm",
        tone === "info" && "border-info/15 bg-info-soft text-ink-soft",
        tone === "warning" && "border-warning/20 bg-warning-soft text-ink-soft",
        className,
      )}
    >
      {title && <p className="mb-0.5 font-medium text-ink">{title}</p>}
      {children}
    </div>
  );
}

const RESULT_ICONS = {
  success: { Icon: CheckCircle2, color: "text-credit" },
  waiting: { Icon: Clock3, color: "text-warning" },
  failed: { Icon: XCircle, color: "text-danger" },
  nothing: { Icon: XCircle, color: "text-muted" },
} as const;

/** How an action ended, such as a payment sent or put on hold, with what the person can do next. */
export function ResultState({
  tone,
  title,
  children,
  actions,
}: {
  tone: keyof typeof RESULT_ICONS;
  title: string;
  children: ReactNode;
  actions?: ReactNode;
}) {
  const { Icon, color } = RESULT_ICONS[tone];
  return (
    <div role="status">
      <Icon className={cn("mx-auto size-8", color)} aria-hidden="true" />
      <h2 className="mt-4 text-lg font-semibold tracking-tight">{title}</h2>
      <p className="mx-auto mt-1 max-w-md text-sm text-muted">{children}</p>
      {actions && <div className="mt-6 flex justify-center gap-2">{actions}</div>}
    </div>
  );
}
