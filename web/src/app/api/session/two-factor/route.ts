import type { NextRequest } from "next/server";
import { twoFactorSignIn } from "@/lib/server/sign-in";

/** Finishes a sign-in with the 6-digit code from the authenticator app. */
export async function POST(request: NextRequest) {
  const body = (await request.json().catch(() => ({}))) as { code?: unknown };
  return twoFactorSignIn(request, body.code);
}
