"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useEffect, useRef } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Amount } from "@/components/money";
import { ErrorState, ResultState } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Spinner } from "@/components/ui/spinner";
import { api, unwrap } from "@/lib/api/client";
import type { TopUp } from "@/lib/api/types";
import { invalidateMoney } from "@/lib/invalidate";
import { keys } from "@/lib/queries";

// Stripe usually confirms within a second or two. Keep asking for a short while, then explain.
const POLL_EVERY_MS = 2_000;
const STOP_POLLING_AFTER = 15;

/** Checks with the bank (which asks Stripe) how a card payment ended, and shows the result. */
export function TopUpReturnView({ sessionId }: { sessionId: string }) {
  const queryClient = useQueryClient();
  const topUp = useQuery({
    queryKey: keys.topUp(sessionId),
    queryFn: () => unwrap(api.POST("/api/v1/top-ups/confirm", { body: { sessionId } })),
    enabled: sessionId !== "",
    retry: 1,
    refetchInterval: (query) =>
      query.state.data?.status === "PENDING" && query.state.dataUpdateCount < STOP_POLLING_AFTER
        ? POLL_EVERY_MS
        : false,
  });

  // Balances shown elsewhere are now out of date. Refresh them once, when the money has arrived.
  const refreshed = useRef(false);
  useEffect(() => {
    if (topUp.data?.status === "COMPLETED" && !refreshed.current) {
      refreshed.current = true;
      void invalidateMoney(queryClient);
    }
  }, [topUp.data?.status, queryClient]);

  return (
    <>
      <PageHeader title="Card top-up" />
      <Panel bodyClassName="px-6 py-10 text-center">
        {sessionId === "" ? (
          <ResultState tone="nothing" title="No payment to check">
            This page is opened by Stripe after a card payment. Start a top-up from one of your accounts.
          </ResultState>
        ) : topUp.isPending ? (
          <div role="status" className="flex flex-col items-center">
            <Spinner className="size-6 text-muted" />
            <p className="mt-4 text-sm text-muted">Checking your payment with Stripe…</p>
          </div>
        ) : topUp.isError ? (
          <ErrorState error={topUp.error} onRetry={() => void topUp.refetch()} className="py-0" />
        ) : (
          <Outcome topUp={topUp.data} stillChecking={topUp.isFetching} />
        )}
      </Panel>
    </>
  );
}

function Outcome({ topUp, stillChecking }: { topUp: TopUp; stillChecking: boolean }) {
  const actions = (
    <>
      <Button asChild variant="secondary">
        <Link href="/dashboard">Back to overview</Link>
      </Button>
      <Button asChild>
        <Link href={`/accounts/${topUp.accountId}`}>View account</Link>
      </Button>
    </>
  );

  if (topUp.status === "COMPLETED") {
    return (
      <ResultState tone="success" title="Money added" actions={actions}>
        <Amount value={topUp.amount} className="font-medium text-ink" /> is now in {topUp.accountName}.
      </ResultState>
    );
  }
  if (topUp.status === "FAILED") {
    return (
      <ResultState tone="failed" title="This payment couldn't be added" actions={actions}>
        Stripe reported a different payment than the one you started, so nothing was added to your account.
      </ResultState>
    );
  }
  return (
    <ResultState
      tone="waiting"
      title={stillChecking ? "Waiting for Stripe to confirm…" : "Not confirmed yet"}
      actions={actions}
    >
      {stillChecking
        ? "This usually takes a few seconds."
        : "Stripe hasn't confirmed this payment. If you cancelled, nothing was charged. If you paid, the money appears in your account as soon as Stripe confirms it."}
    </ResultState>
  );
}
