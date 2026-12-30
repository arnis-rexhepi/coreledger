import "server-only";
import { cookies } from "next/headers";
import { NextResponse, type NextRequest } from "next/server";
import type { components } from "@/lib/api/schema";
import type { TokenResponse } from "@/lib/api/types";
import { serverEnv } from "./env";
import { clientOf, isSameOrigin, problem } from "./request";
import { cookieNames, homeFor, setSessionCookies } from "./session";
import { readJson, upstream, type Client } from "./upstream";

type SignInResponse = components["schemas"]["SignInResponse"];

/** Which sign-in endpoint to use. Customers and staff each have their own. */
export type Portal = "customer" | "staff";

const LOGIN_PATH: Record<Portal, string> = {
  customer: "/api/v1/auth/login",
  staff: "/api/v1/auth/staff/login",
};

/** What the browser gets back from a sign-in step. Tokens never leave the server. */
export type SignInStepResult =
  | { step: "AUTHENTICATED"; home: string }
  | {
      step: "TWO_FACTOR_REQUIRED" | "TWO_FACTOR_SETUP_REQUIRED";
      expiresAt: string;
      // Only for a first staff sign-in: what the authenticator app needs.
      secret?: string | null;
      otpauthUri?: string | null;
    };

const UNAVAILABLE = () =>
  problem(503, "API_UNAVAILABLE", "CoreLedger is not reachable right now. Please try again shortly.");

async function post(path: string, body: unknown, client: Client): Promise<Response> {
  return upstream(
    path,
    { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) },
    { client },
  );
}

/** The browser's answer once tokens exist: cookies set, plus where to go next. */
function signedIn(tokens: TokenResponse): NextResponse {
  const result = NextResponse.json({
    step: "AUTHENTICATED",
    home: homeFor(tokens.user.role),
  } satisfies SignInStepResult);
  setSessionCookies(result, tokens);
  result.cookies.delete(cookieNames().challenge);
  return result;
}

/** A password step that needs a code next: the challenge token is kept in an httpOnly cookie. */
function awaitingCode(result: SignInResponse): NextResponse {
  const challenge = result.challenge!;
  const response = NextResponse.json({
    step: result.step as "TWO_FACTOR_REQUIRED" | "TWO_FACTOR_SETUP_REQUIRED",
    expiresAt: challenge.expiresAt,
    secret: challenge.secret,
    otpauthUri: challenge.otpauthUri,
  } satisfies SignInStepResult);
  response.cookies.set(cookieNames().challenge, challenge.challengeToken, {
    httpOnly: true,
    secure: serverEnv().secureCookies,
    sameSite: "strict",
    path: "/",
    expires: new Date(challenge.expiresAt),
  });
  return response;
}

async function passThroughError(response: Response): Promise<Response> {
  const payload = await readJson(response);
  return Response.json(payload ?? { status: response.status }, { status: response.status });
}

/** First sign-in step: email and password on the customer or the staff page. */
export async function passwordSignIn(request: NextRequest, portal: Portal, body: unknown): Promise<Response> {
  if (!isSameOrigin(request)) return problem(403, "FORBIDDEN", "This request came from another website.");
  let response: Response;
  try {
    response = await post(LOGIN_PATH[portal], body, clientOf(request));
  } catch {
    return UNAVAILABLE();
  }
  if (!response.ok) return passThroughError(response);
  const result = (await readJson(response)) as SignInResponse;
  return result.step === "AUTHENTICATED" && result.tokens ? signedIn(result.tokens) : awaitingCode(result);
}

/** Second step: the code from the authenticator app, answered against the challenge cookie. */
export async function twoFactorSignIn(request: NextRequest, code: unknown): Promise<Response> {
  if (!isSameOrigin(request)) return problem(403, "FORBIDDEN", "This request came from another website.");
  const challengeToken = (await cookies()).get(cookieNames().challenge)?.value;
  if (!challengeToken) {
    return problem(
      401,
      "TWO_FACTOR_CHALLENGE_EXPIRED",
      "This sign-in has expired. Please enter your password again.",
    );
  }
  let response: Response;
  try {
    response = await post("/api/v1/auth/two-factor", { challengeToken, code }, clientOf(request));
  } catch {
    return UNAVAILABLE();
  }
  if (!response.ok) return passThroughError(response);
  return signedIn((await readJson(response)) as TokenResponse);
}

/** Sign-up: creates the customer and signs them in straight away. */
export async function registerAndSignIn(request: NextRequest, body: unknown): Promise<Response> {
  if (!isSameOrigin(request)) return problem(403, "FORBIDDEN", "This request came from another website.");
  let response: Response;
  try {
    response = await post("/api/v1/auth/register", body, clientOf(request));
  } catch {
    return UNAVAILABLE();
  }
  if (!response.ok) return passThroughError(response);
  return signedIn((await readJson(response)) as TokenResponse);
}

/**
 * Signs in one of the demo users entirely on the server. The demo operator still goes through
 * two-factor: the server computes the code from the demo secret, exactly as a phone would.
 */
export async function demoSignIn(
  request: NextRequest,
  who: "customer" | "staff",
  codeFor: (secret: string) => string,
): Promise<Response> {
  if (!isSameOrigin(request)) return problem(403, "FORBIDDEN", "This request came from another website.");
  const demo = serverEnv().demo[who];
  if (!demo) return problem(404, "NOT_FOUND", "Demo access is not available.");
  const client = clientOf(request);
  try {
    const login = await post(LOGIN_PATH[who], { email: demo.email, password: demo.password }, client);
    if (!login.ok) return passThroughError(login);
    const result = (await readJson(login)) as SignInResponse;
    if (result.step === "AUTHENTICATED" && result.tokens) return signedIn(result.tokens);
    if (who !== "staff" || !result.challenge || !("totpSecret" in demo)) {
      return problem(409, "DEMO_UNAVAILABLE", "The demo account needs a code we don't have.");
    }
    const verified = await post(
      "/api/v1/auth/two-factor",
      { challengeToken: result.challenge.challengeToken, code: codeFor(demo.totpSecret) },
      client,
    );
    if (!verified.ok) return passThroughError(verified);
    return signedIn((await readJson(verified)) as TokenResponse);
  } catch {
    return UNAVAILABLE();
  }
}
