import "server-only";
import type { TokenResponse } from "@/lib/api/types";
import { readJson, upstream, type Client } from "./upstream";

type Outcome = TokenResponse | null;

// Requests that are refreshing right now, and results from the last few seconds, keyed by the
// refresh token they used. A page often fires several API calls at once; when the access token
// has just expired they would all try to refresh. Sharing one refresh keeps them from racing.
const inFlight = new Map<string, Promise<Outcome>>();
const recent = new Map<string, { outcome: Outcome; until: number }>();
const REUSE_MS = 10_000;

/**
 * Swaps a refresh token for a new token pair. Returns null when the session can't be renewed
 * (expired, signed out, or revoked), which means the user has to sign in again.
 */
export function refreshTokens(refreshToken: string, client?: Client): Promise<Outcome> {
  const now = Date.now();
  const cached = recent.get(refreshToken);
  if (cached && cached.until > now) return Promise.resolve(cached.outcome);

  let pending = inFlight.get(refreshToken);
  if (!pending) {
    pending = requestRefresh(refreshToken, client).finally(() => inFlight.delete(refreshToken));
    inFlight.set(refreshToken, pending);
    pending.then((outcome) => {
      recent.set(refreshToken, { outcome, until: Date.now() + REUSE_MS });
      prune();
    });
  }
  return pending;
}

async function requestRefresh(refreshToken: string, client?: Client): Promise<Outcome> {
  try {
    const response = await upstream(
      "/api/v1/auth/refresh",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken }),
      },
      { client },
    );
    if (!response.ok) return null;
    return (await readJson(response)) as TokenResponse;
  } catch {
    return null;
  }
}

function prune() {
  const now = Date.now();
  for (const [key, value] of recent) {
    if (value.until <= now) recent.delete(key);
  }
}
