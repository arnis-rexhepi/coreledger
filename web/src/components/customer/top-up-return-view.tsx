"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, Clock3, XCircle } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, type ReactNode } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Amount } from "@/components/money";
import { ErrorState } from "@/components/states";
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
          <Result
            icon={<XCircle className="mx-auto size-8 text-muted" aria-hidden="true" />}
            title="No payment to check"
            text="This page is opened by Stripe after a card payment. Start a top-up from one of your accounts."
          />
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
    <div className="mt-6 flex justify-center gap-2">
      <Button asChild variant="secondary">
        <Link href="/dashboard">Back to overview</Link>
      </Button>
      <Button asChild>
        <Link href={`/accounts/${topUp.accountId}`}>View account</Link>
      </Button>
    </div>
  );

  if (topUp.status === "COMPLETED") {
    return (
      <Result
        icon={<CheckCircle2 className="mx-auto size-8 text-credit" aria-hidden="true" />}
        title="Money added"
        text={
          <>
            <Amount value={topUp.amount} className="font-medium text-ink" /> is now in {topUp.accountName}.
          </>
        }
        actions={actions}
      />
    );
  }
  if (topUp.status === "FAILED") {
    return (
      <Result
        icon={<XCircle className="mx-auto size-8 text-danger" aria-hidden="true" />}
        title="This payment couldn't be added"
        text="Stripe reported a different payment than the one you started, so nothing was added to your account."
        actions={actions}
      />
    );
  }
  return (
    <Result
      icon={<Clock3 className="mx-auto size-8 text-warning" aria-hidden="true" />}
      title={stillChecking ? "Waiting for Stripe to confirm…" : "Not confirmed yet"}
      text={
        stillChecking
          ? "This usually takes a few seconds."
          : "Stripe hasn't confirmed this payment. If you cancelled, nothing was charged. If you paid, the money appears in your account as soon as Stripe confirms it."
      }
      actions={actions}
    />
  );
}

function Result({
  icon,
  title,
  text,
  actions,
}: {
  icon: ReactNode;
  title: string;
  text: ReactNode;
  actions?: ReactNode;
}) {
  return (
    <div role="status">
      {icon}
      <h2 className="mt-4 text-lg font-semibold tracking-tight">{title}</h2>
      <p className="mx-auto mt-1 max-w-md text-sm text-muted">{text}</p>
      {actions}
    </div>
  );
}
