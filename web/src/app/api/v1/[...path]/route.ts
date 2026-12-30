import { cookies } from "next/headers";
import { NextResponse, type NextRequest } from "next/server";
import type { TokenResponse } from "@/lib/api/types";
import { clientOf, isSameOrigin, problem } from "@/lib/server/request";
import { clearSessionCookies, cookieNames, expiresSoon, setSessionCookies } from "@/lib/server/session";
import { refreshTokens } from "@/lib/server/tokens";
import { upstream } from "@/lib/server/upstream";

type Context = { params: Promise<{ path: string[] }> };

// Request headers the browser may pass on to the API. Everything else (cookies included) stays here.
const FORWARDED_REQUEST_HEADERS = ["content-type", "accept", "idempotency-key"];
// Response headers worth passing back to the browser.
const FORWARDED_RESPONSE_HEADERS = ["content-type", "content-disposition", "idempotent-replayed", "location"];

/**
 * Forwards browser API calls with the user's access token attached: notification calls go to the
 * notification service, everything else to the ledger API. If the token is about to expire it is
 * renewed first, and a 401 is retried once with a fresh token.
 */
async function forward(request: NextRequest, { params }: Context): Promise<Response> {
  const { path } = await params;
  // Token endpoints are handled by /api/session so tokens never reach the browser.
  if (path[0] === "auth") {
    return problem(404, "NOT_FOUND", "Not found");
  }
  const mutating = !["GET", "HEAD"].includes(request.method);
  if (mutating && !isSameOrigin(request)) {
    return problem(403, "FORBIDDEN", "This request came from another website.");
  }

  const jar = await cookies();
  const names = cookieNames();
  const refreshToken = jar.get(names.refresh)?.value;
  let accessToken = jar.get(names.access)?.value;
  let renewed: TokenResponse | null = null;
  let sessionLost = false;

  const client = clientOf(request);
  const service = path[0] === "notifications" ? "notifications" : "ledger";

  if ((!accessToken || expiresSoon(accessToken)) && refreshToken) {
    renewed = await refreshTokens(refreshToken, client);
    if (renewed) accessToken = renewed.accessToken;
    else sessionLost = true;
  }

  const headers = new Headers();
  for (const name of FORWARDED_REQUEST_HEADERS) {
    const value = request.headers.get(name);
    if (value) headers.set(name, value);
  }

  const body = mutating ? await request.arrayBuffer() : undefined;
  const target = `/api/v1/${path.map(encodeURIComponent).join("/")}${request.nextUrl.search}`;
  const send = (token: string | undefined) => {
    const outgoing = new Headers(headers);
    if (token) outgoing.set("authorization", `Bearer ${token}`);
    return upstream(target, { method: request.method, headers: outgoing, body }, { client, service });
  };

  let response: Response;
  try {
    response = await send(accessToken);
    if (response.status === 401 && refreshToken && !renewed && !sessionLost) {
      renewed = await refreshTokens(refreshToken, client);
      if (renewed) response = await send(renewed.accessToken);
      else sessionLost = true;
    }
  } catch {
    return problem(
      503,
      "API_UNAVAILABLE",
      "CoreLedger is not reachable right now. Please try again shortly.",
    );
  }

  const responseHeaders = new Headers({ "cache-control": "no-store" });
  for (const name of FORWARDED_RESPONSE_HEADERS) {
    const value = response.headers.get(name);
    if (value) responseHeaders.set(name, value);
  }
  const hasBody = response.status !== 204 && response.status !== 304;
  const result = new NextResponse(hasBody ? response.body : null, {
    status: response.status,
    headers: responseHeaders,
  });
  if (renewed) setSessionCookies(result, renewed);
  else if (sessionLost) clearSessionCookies(result);
  return result;
}

export const GET = forward;
export const POST = forward;
export const PUT = forward;
export const PATCH = forward;
export const DELETE = forward;
