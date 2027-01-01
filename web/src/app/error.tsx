"use client";

import Link from "next/link";
import { StatusScreen } from "@/components/status-screen";
import { Button } from "@/components/ui/button";

/** Shown when a page crashes while rendering. Offers a retry instead of a blank screen. */
export default function ErrorPage({ reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <StatusScreen
      code="500"
      title="Something went wrong"
      actions={
        <>
          <Button onClick={reset}>Try again</Button>
          <Button asChild variant="secondary">
            <Link href="/">Back to the start</Link>
          </Button>
        </>
      }
    >
      This page hit an unexpected problem. Your money is safe: nothing changes unless you confirm it.
    </StatusScreen>
  );
}
