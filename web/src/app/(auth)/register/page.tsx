import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { RegisterForm } from "@/components/auth/register-form";
import { getSession, homeFor, safeNextPath } from "@/lib/server/session";

export const metadata: Metadata = { title: "Open an account" };

type Props = { searchParams: Promise<{ next?: string }> };

/** Customer sign-up. Creates the profile and a first account in one step. */
export default async function RegisterPage({ searchParams }: Props) {
  const params = await searchParams;
  const next = params.next ? safeNextPath(params.next, "") || undefined : undefined;
  const session = await getSession();
  if (session.kind === "active") redirect(homeFor(session.user.role));

  return (
    <>
      <h1 className="text-xl font-semibold tracking-tight">Open an account</h1>
      <p className="mt-1 text-sm text-muted">
        Already a customer?{" "}
        <Link
          href={next ? `/login?next=${encodeURIComponent(next)}` : "/login"}
          className="font-medium text-brand hover:underline"
        >
          Sign in
        </Link>
      </p>
      <div className="mt-8">
        <RegisterForm next={next} />
      </div>
    </>
  );
}
