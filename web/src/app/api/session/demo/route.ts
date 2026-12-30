import type { NextRequest } from "next/server";
import { demoSignIn } from "@/lib/server/sign-in";
import { totpCode } from "@/lib/server/totp";

/** Signs in as one of the demo users, when demo access is configured for this deployment. */
export async function POST(request: NextRequest) {
  const body = (await request.json().catch(() => ({}))) as { as?: string };
  const who = body.as === "staff" ? "staff" : "customer";
  return demoSignIn(request, who, (secret) => totpCode(secret));
}
