import type { NextRequest } from "next/server";
import { passwordSignIn } from "@/lib/server/sign-in";

/** Staff sign-in. Always continues with a two-factor code, or its setup on a first sign-in. */
export async function POST(request: NextRequest) {
  const body = await request.json().catch(() => ({}));
  return passwordSignIn(request, "staff", body);
}
