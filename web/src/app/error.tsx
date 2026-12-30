"use client";

import { Button } from "@/components/ui/button";

/** Shown when a page crashes while rendering. Offers a retry instead of a blank screen. */
export default function ErrorPage({ reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <div className="flex min-h-[60dvh] flex-col items-center justify-center px-6 text-center">
      <h1 className="text-xl font-semibold tracking-tight">Something went wrong</h1>
      <p className="mt-1 max-w-sm text-sm text-muted">
        This page hit an unexpected problem. Your money is safe: nothing is changed unless you confirm it.
      </p>
      <Button variant="secondary" className="mt-6" onClick={reset}>
        Try again
      </Button>
    </div>
  );
}
