"use client";

import { useCallback, useRef } from "react";
import { newIdempotencyKey } from "@/lib/api/client";

/**
 * Gives one idempotency key per payment the user means to make. Pressing "Confirm" again after
 * a timeout reuses the key, so the bank can't move the money twice. Changing the details, or
 * finishing successfully, starts a new key, because that's a different payment.
 */
export function useIdempotencyKey() {
  const last = useRef<{ fingerprint: string; key: string } | null>(null);

  const keyFor = useCallback((payload: unknown) => {
    const fingerprint = JSON.stringify(payload);
    if (last.current?.fingerprint !== fingerprint) {
      last.current = { fingerprint, key: newIdempotencyKey() };
    }
    return last.current.key;
  }, []);

  const reset = useCallback(() => {
    last.current = null;
  }, []);

  return { keyFor, reset };
}
