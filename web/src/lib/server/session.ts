import "server-only";
import { createRemoteJWKSet, decodeJwt, jwtVerify } from "jose";
import { cookies, headers } from "next/headers";
import { redirect } from "next/navigation";
import type { NextResponse } from "next/server";
import type { Role, TokenResponse } from "@/lib/api/types";
import { isStaff } from "@/lib/roles";
import { serverEnv } from "./env";

/** The signed-in person, as read from their verified access token. */
export type SessionUser = { id: string; email: string; name: string; role: Role };

export type SessionState =
  | { kind: "active"; user: SessionUser }
  | { kind: "expired" } // access token gone or expired, but a refresh token may renew it
  | { kind: "anonymous" };

/**
 * Cookie names. With HTTPS the "__Host-" prefix makes the browser refuse cookies that weren't set
 * by this exact host over a secure connection.
 */
export function cookieNames() {
  const prefix = serverEnv().secureCookies ? "__Host-" : "";
  return {
    access: `${prefix}cl_session`,
    refresh: `${prefix}cl_refresh`,
    // A sign-in waiting for its two-factor code. Kept server-side like the tokens.
    challenge: `${prefix}cl_challenge`,
  };
}

const ROLES: readonly Role[] = ["CUSTOMER", "OPERATOR", "ADMIN"];

let jwks: ReturnType<typeof createRemoteJWKSet> | undefined;

function keySet() {
  jwks ??= createRemoteJWKSet(new URL("/.well-known/jwks.json", serverEnv().apiUrl), {
    cooldownDuration: 30_000,
    cacheMaxAge: 10 * 60_000,
  });
  return jwks;
}

/** Checks the token's signature against the API's public key. Returns null if it isn't valid. */
export async function verifyAccessToken(token: string): Promise<SessionUser | null> {
  try {
    const { payload } = await jwtVerify(token, keySet(), {
      issuer: serverEnv().jwtIssuer,
      algorithms: ["RS256"],
    });
    const roles = Array.isArray(payload.roles) ? payload.roles : [];
    const role = ROLES.find((known) => roles.includes(known));
    if (!role || typeof payload.sub !== "string") return null;
    return {
      id: payload.sub,
      email: String(payload.email ?? ""),
      name: String(payload.name ?? ""),
      role,
    };
  } catch {
    return null;
  }
}

/** True when the token expires within the margin, so it's worth refreshing before using it. */
export function expiresSoon(token: string, marginSeconds = 30): boolean {
  try {
    const { exp } = decodeJwt(token);
    return typeof exp !== "number" || exp * 1000 - Date.now() < marginSeconds * 1000;
  } catch {
    return true;
  }
}

/** Reads the session from the request cookies (for Server Components and route handlers). */
export async function getSession(): Promise<SessionState> {
  const jar = await cookies();
  const names = cookieNames();
  const access = jar.get(names.access)?.value;
  if (access) {
    const user = await verifyAccessToken(access);
    if (user) return { kind: "active", user };
  }
  return jar.get(names.refresh)?.value ? { kind: "expired" } : { kind: "anonymous" };
}

/** Where a user with this role lands after signing in. */
export function homeFor(role: Role): "/staff" | "/dashboard" {
  return isStaff(role) ? "/staff" : "/dashboard";
}

/** The sign-in page for a part of the site: staff and customers sign in separately. */
export function signInPageFor(path: string): "/staff/sign-in" | "/login" {
  return path === "/staff" || path.startsWith("/staff/") ? "/staff/sign-in" : "/login";
}

/**
 * Guards a section of the app. Sends anonymous visitors to the right sign-in page, renews an
 * expired session through the refresh route, and sends people with the wrong role to their own
 * home page. The API checks permissions again on every request; this only decides what to render.
 */
async function requireSession(allowed: (role: Role) => boolean, fallbackPath: string): Promise<SessionUser> {
  const session = await getSession();
  const path = (await headers()).get("x-pathname") ?? fallbackPath;
  if (session.kind === "expired") {
    redirect(`/api/session/refresh?next=${encodeURIComponent(path)}`);
  }
  if (session.kind === "anonymous") {
    redirect(`${signInPageFor(path)}?next=${encodeURIComponent(path)}`);
  }
  if (!allowed(session.user.role)) {
    redirect(homeFor(session.user.role));
  }
  return session.user;
}

/** For customer pages. */
export function requireCustomer(): Promise<SessionUser> {
  return requireSession((role) => role === "CUSTOMER", "/dashboard");
}

/** For the staff console: operators and admins. */
export function requireStaff(): Promise<SessionUser> {
  return requireSession(isStaff, "/staff");
}

/** Stores a new token pair in httpOnly cookies that page scripts cannot read. */
export function setSessionCookies(response: NextResponse, tokens: TokenResponse) {
  const names = cookieNames();
  const secure = serverEnv().secureCookies;
  const base = { httpOnly: true, secure, sameSite: "lax" as const, path: "/" };
  response.cookies.set(names.access, tokens.accessToken, {
    ...base,
    expires: new Date(tokens.accessTokenExpiresAt),
  });
  response.cookies.set(names.refresh, tokens.refreshToken, {
    ...base,
    expires: new Date(tokens.refreshTokenExpiresAt),
  });
}

export function clearSessionCookies(response: NextResponse) {
  const names = cookieNames();
  const secure = serverEnv().secureCookies;
  for (const name of [names.access, names.refresh, names.challenge]) {
    response.cookies.set(name, "", { httpOnly: true, secure, sameSite: "lax", path: "/", maxAge: 0 });
  }
}

/**
 * Only allows redirects to paths on this site, so a crafted "?next=https://evil.example"
 * link can't send someone elsewhere after they sign in.
 */
export function safeNextPath(next: string | null | undefined, fallback: string): string {
  if (!next || !next.startsWith("/") || next.startsWith("//") || next.startsWith("/\\")) return fallback;
  if (next.startsWith("/api/")) return fallback;
  return next;
}
