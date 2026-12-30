import type { NextRequest } from "next/server";
import { registerAndSignIn } from "@/lib/server/sign-in";

/** Creates a customer, opens their first account and starts a cookie session. */
export async function POST(request: NextRequest) {
  const body = await request.json().catch(() => ({}));
  return registerAndSignIn(request, body);
}
