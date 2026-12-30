import type { NextRequest } from "next/server";
import { passwordSignIn } from "@/lib/server/sign-in";

/** Customer sign-in. Answers with the next step: signed in, or "enter your code". */
export async function POST(request: NextRequest) {
  const body = await request.json().catch(() => ({}));
  return passwordSignIn(request, "customer", body);
}
