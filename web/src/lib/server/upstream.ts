import "server-only";
import { serverEnv } from "./env";

/** The browser behind a request, passed on so the API can show "signed in from" and rate-limit fairly. */
export type Client = { ip?: string; userAgent?: string };

type Options = { client?: Client; service?: "ledger" | "notifications" };

/**
 * Calls a backend service from the Next.js server. Never cached: every answer is about live money.
 * The ledger API only trusts the forwarded IP when the shared proxy secret comes with it.
 */
export function upstream(path: string, init: RequestInit = {}, options: Options = {}): Promise<Response> {
  const env = serverEnv();
  const service = options.service ?? "ledger";
  const headers = new Headers(init.headers);
  if (service === "ledger" && env.proxySecret) headers.set("x-proxy-secret", env.proxySecret);
  if (options.client?.ip) headers.set("x-forwarded-for", options.client.ip);
  if (options.client?.userAgent) headers.set("user-agent", options.client.userAgent);
  const base = service === "ledger" ? env.apiUrl : env.notificationsUrl;
  return fetch(`${base}${path}`, { ...init, headers, cache: "no-store", redirect: "manual" });
}

/** Reads a JSON body without failing on empty or non-JSON responses. */
export async function readJson(response: Response): Promise<unknown> {
  const text = await response.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}
