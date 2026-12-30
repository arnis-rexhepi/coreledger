"use client";

import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { Toaster } from "sonner";
import { WakeGate } from "@/components/app/wake-gate";
import { ApiError } from "@/lib/api/errors";
import { reportIfApiUnavailable } from "@/lib/wake";

// When the session can't be renewed any more, go to sign-in and come back here afterwards.
function handleSessionEnd(error: unknown) {
  if (error instanceof ApiError && error.status === 401 && typeof window !== "undefined") {
    const { pathname, search, origin } = window.location;
    const staff = pathname === "/staff" || pathname.startsWith("/staff/");
    const signIn = new URL(staff ? "/staff/sign-in" : "/login", origin);
    signIn.searchParams.set("expired", "1");
    signIn.searchParams.set("next", `${pathname}${search}`);
    // A full page load on purpose: it throws away everything held in memory for the old session.
    window.location.assign(signIn.href);
  }
}

function handleError(error: unknown) {
  handleSessionEnd(error);
  if (error instanceof ApiError) reportIfApiUnavailable(error.status);
}

// Retry only problems that may go away by themselves: network blips and server errors.
function shouldRetry(failureCount: number, error: unknown) {
  if (error instanceof ApiError && error.status > 0 && error.status < 500) return false;
  return failureCount < 2;
}

/** App-wide client state: the data cache, toast notifications and the waking-up screen. */
export function Providers({ children }: { children: ReactNode }) {
  const [client] = useState(
    () =>
      new QueryClient({
        queryCache: new QueryCache({ onError: handleError }),
        mutationCache: new MutationCache({ onError: handleError }),
        defaultOptions: {
          queries: { staleTime: 15_000, retry: shouldRetry, refetchOnWindowFocus: true },
          // Never retry a mutation automatically: the user decides whether to send money again.
          mutations: { retry: false },
        },
      }),
  );

  return (
    <QueryClientProvider client={client}>
      {children}
      <WakeGate />
      <Toaster
        position="bottom-right"
        toastOptions={{
          classNames: {
            toast: "!rounded-md !border-rule !bg-surface !text-ink !shadow-pop !font-sans !text-[0.8125rem]",
            description: "!text-muted",
          },
        }}
      />
    </QueryClientProvider>
  );
}
