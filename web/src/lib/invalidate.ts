"use client";

import type { QueryClient } from "@tanstack/react-query";

/** After money moves, refetch everything that shows balances or history. */
export function invalidateMoney(queryClient: QueryClient) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: ["accounts"] }),
    queryClient.invalidateQueries({ queryKey: ["transactions"] }),
    queryClient.invalidateQueries({ queryKey: ["scheduled"] }),
    queryClient.invalidateQueries({ queryKey: ["admin"] }),
    // Paying someone can change "recent recipients", and paying a link closes a request.
    queryClient.invalidateQueries({ queryKey: ["payees"] }),
    queryClient.invalidateQueries({ queryKey: ["payment-requests"] }),
  ]);
}
