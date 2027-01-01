import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { AuthHeading } from "@/components/auth/auth-heading";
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
      <AuthHeading title="Open an account">
        Already a customer?{" "}
        <Link
          href={next ? `/login?next=${encodeURIComponent(next)}` : "/login"}
          className="font-medium text-brand hover:underline"
        >
          Sign in
        </Link>
      </AuthHeading>
      <div className="mt-8">
        <RegisterForm next={next} />
      </div>
    </>
  );
}
