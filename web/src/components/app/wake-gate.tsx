"use client";

import { useQueryClient } from "@tanstack/react-query";
import { usePathname, useRouter } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { Spinner } from "@/components/ui/spinner";
import { API_UNAVAILABLE_EVENT, wakeVariant } from "@/lib/wake";
import { cn } from "@/lib/utils";

type Phase = "checking" | "ready" | "waking" | "slow";

const POLL_MS = 3_000;
// A cold start usually takes about a minute; after this long, say so and offer a retry.
const SLOW_AFTER_MS = 100_000;
const EXPECTED_MS = 60_000;

async function apiReady(): Promise<boolean> {
  try {
    const response = await fetch("/api/status", { cache: "no-store" });
    if (!response.ok) return false;
    const body = (await response.json()) as { ready?: boolean };
    return body.ready === true;
  } catch {
    return false;
  }
}

/**
 * The live demo runs on free servers that sleep when nobody visits and take about a minute to
 * start. While that happens this shows a calm "waking up" message instead of errors, and when the
 * API answers it reloads the page's data by itself.
 */
export function WakeGate() {
  const pathname = usePathname();
  const router = useRouter();
  const queryClient = useQueryClient();
  const [phase, setPhase] = useState<Phase>("checking");
  const [elapsed, setElapsed] = useState(0);
  const startedAt = useRef(0);

  const startWaiting = useCallback(() => {
    startedAt.current = Date.now();
    setElapsed(0);
    setPhase("waking");
  }, []);

  // Ask once when the page loads. Asking also starts waking a sleeping server early.
  useEffect(() => {
    let cancelled = false;
    void apiReady().then((ready) => {
      if (cancelled) return;
      if (ready) setPhase("ready");
      else startWaiting();
    });
    return () => {
      cancelled = true;
    };
  }, [startWaiting]);

  // Any request that finds the API unreachable later on shows the screen again.
  useEffect(() => {
    const onUnavailable = () => setPhase((current) => (current === "ready" ? "waking" : current));
    window.addEventListener(API_UNAVAILABLE_EVENT, onUnavailable);
    return () => window.removeEventListener(API_UNAVAILABLE_EVENT, onUnavailable);
  }, []);

  const waiting = phase === "waking" || phase === "slow";

  useEffect(() => {
    if (!waiting) return;
    if (startedAt.current === 0) startedAt.current = Date.now();
    let cancelled = false;
    const timer = window.setInterval(async () => {
      const spent = Date.now() - startedAt.current;
      setElapsed(spent);
      if (spent > SLOW_AFTER_MS) setPhase("slow");
      if (await apiReady()) {
        if (cancelled) return;
        startedAt.current = 0;
        setPhase("ready");
        // Fetch everything again now that the API answers, both client data and server-rendered parts.
        void queryClient.invalidateQueries();
        router.refresh();
      }
    }, POLL_MS);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
    };
  }, [waiting, queryClient, router]);

  if (!waiting) return null;

  const progress = Math.min(95, Math.round((elapsed / EXPECTED_MS) * 100));
  const slow = phase === "slow";

  if (wakeVariant(pathname) === "banner") {
    return (
      <div role="status" className="fixed inset-x-0 bottom-4 z-50 flex justify-center px-4 print:hidden">
        <div className="flex items-center gap-2.5 rounded-full border border-rule bg-surface px-4 py-2 text-[0.8125rem] text-ink-soft shadow-pop">
          <Spinner className="text-brand" />
          {slow
            ? "The demo server is taking longer than usual to start."
            : "Starting the demo server. This takes about a minute."}
        </div>
      </div>
    );
  }

  return (
    <div
      role="status"
      aria-live="polite"
      className="fixed inset-0 z-50 flex items-center justify-center bg-surface/85 p-4 backdrop-blur-sm print:hidden"
    >
      <div className="w-full max-w-sm rounded-lg border border-rule bg-surface p-6 shadow-pop">
        <div className="flex items-center gap-2.5">
          <Spinner className="text-brand" />
          <p className="font-medium text-ink">{slow ? "Still waking up" : "Waking up the bank"}</p>
        </div>
        <p className="mt-3 text-[0.8125rem] leading-relaxed text-muted">
          {slow
            ? "This is taking longer than usual. You can keep waiting, or try again."
            : "The live demo runs on a free server that sleeps when nobody is using it. Starting it takes about a minute, and this page carries on by itself."}
        </p>
        <div className="mt-5 h-1 overflow-hidden rounded-full bg-sunken" aria-hidden="true">
          <div
            className={cn("h-full rounded-full bg-brand transition-[width] duration-1000 ease-out")}
            style={{ width: `${progress}%` }}
          />
        </div>
        {slow && (
          <Button variant="secondary" className="mt-5 w-full" onClick={() => window.location.reload()}>
            Try again
          </Button>
        )}
      </div>
    </div>
  );
}
