import { serverEnv } from "@/lib/server/env";

// A sleeping free server is still starting after this long, so the answer is "not ready yet".
const READY_TIMEOUT_MS = 4_000;

/**
 * Says whether the ledger API is ready to use. Asking is also what wakes a sleeping free server,
 * so the waking-up screen calls this until the answer is yes.
 */
export async function GET(): Promise<Response> {
  const env = serverEnv();
  // Wake the notification service at the same time. Its answer doesn't matter here.
  fetch(`${env.notificationsUrl}/actuator/health`, { cache: "no-store" }).catch(() => undefined);

  let ready = false;
  try {
    const response = await fetch(`${env.apiUrl}/actuator/health/readiness`, {
      cache: "no-store",
      signal: AbortSignal.timeout(READY_TIMEOUT_MS),
    });
    ready = response.ok;
  } catch {
    ready = false;
  }
  return Response.json({ ready }, { headers: { "cache-control": "no-store" } });
}
