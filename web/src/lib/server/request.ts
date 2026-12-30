import "server-only";
import type { NextRequest } from "next/server";
import type { Client } from "./upstream";

/**
 * Blocks cross-site form posts and scripted requests from other websites (CSRF). Browsers send
 * an Origin header on these requests, and it must match the host the request was sent to.
 */
export function isSameOrigin(request: NextRequest): boolean {
  const origin = request.headers.get("origin");
  if (!origin) {
    return request.headers.get("sec-fetch-site") !== "cross-site";
  }
  const host = request.headers.get("x-forwarded-host") ?? request.headers.get("host");
  try {
    return new URL(origin).host === host;
  } catch {
    return false;
  }
}

/** The visitor's IP, passed to the API so the audit log records who acted from where. */
export function clientIp(request: NextRequest): string | undefined {
  return clientFromHeaders(request.headers).ip;
}

/** IP and user agent of the browser, for the API's audit log and its list of signed-in devices. */
export function clientOf(request: NextRequest): Client {
  return clientFromHeaders(request.headers);
}

/** The same, from the headers of a page request (Server Components have no request object). */
export function clientFromHeaders(headers: Pick<Headers, "get">): Client {
  const forwarded = headers.get("x-forwarded-for");
  return {
    ip: forwarded?.split(",")[0]?.trim() || headers.get("x-real-ip") || undefined,
    userAgent: headers.get("user-agent") ?? undefined,
  };
}

/** A problem-details JSON response in the same format the API uses. */
export function problem(status: number, code: string, detail: string): Response {
  return Response.json(
    { status, code, detail },
    { status, headers: { "Content-Type": "application/problem+json" } },
  );
}
