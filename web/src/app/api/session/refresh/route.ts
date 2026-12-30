import { cookies } from "next/headers";
import { NextResponse, type NextRequest } from "next/server";
import { clientOf } from "@/lib/server/request";
import {
  clearSessionCookies,
  cookieNames,
  safeNextPath,
  setSessionCookies,
  signInPageFor,
} from "@/lib/server/session";
import { refreshTokens } from "@/lib/server/tokens";

/**
 * Renews an expired session, then sends the browser back to the page it asked for. Pages can't
 * set cookies while rendering, so they redirect here instead.
 */
export async function GET(request: NextRequest) {
  const next = safeNextPath(request.nextUrl.searchParams.get("next"), "/dashboard");
  const refreshToken = (await cookies()).get(cookieNames().refresh)?.value;
  const tokens = refreshToken ? await refreshTokens(refreshToken, clientOf(request)) : null;
  if (!tokens) {
    const response = NextResponse.redirect(
      new URL(`${signInPageFor(next)}?expired=1&next=${encodeURIComponent(next)}`, request.url),
    );
    clearSessionCookies(response);
    return response;
  }
  const response = NextResponse.redirect(new URL(next, request.url));
  setSessionCookies(response, tokens);
  return response;
}
