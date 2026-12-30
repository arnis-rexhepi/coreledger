import { cookies } from "next/headers";
import { NextResponse, type NextRequest } from "next/server";
import { clientOf, isSameOrigin, problem } from "@/lib/server/request";
import { clearSessionCookies, cookieNames } from "@/lib/server/session";
import { upstream } from "@/lib/server/upstream";

/** Ends the session: revokes the refresh token at the API and removes the cookies. */
export async function POST(request: NextRequest) {
  if (!isSameOrigin(request)) {
    return problem(403, "FORBIDDEN", "This request came from another website.");
  }
  const refreshToken = (await cookies()).get(cookieNames().refresh)?.value;
  if (refreshToken) {
    // Sign-out still completes locally if the API can't be reached.
    await upstream(
      "/api/v1/auth/logout",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken }),
      },
      { client: clientOf(request) },
    ).catch(() => undefined);
  }
  const response = new NextResponse(null, { status: 204 });
  clearSessionCookies(response);
  return response;
}
