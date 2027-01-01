import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { AuthHeading } from "@/components/auth/auth-heading";
import { SignInFlow } from "@/components/auth/sign-in-flow";
import { serverEnv } from "@/lib/server/env";
import { getSession, homeFor, safeNextPath } from "@/lib/server/session";

export const metadata: Metadata = { title: "Sign in" };

type Props = { searchParams: Promise<{ next?: string; expired?: string }> };

/** Customer sign-in. People who are already signed in go straight to their home page. */
export default async function LoginPage({ searchParams }: Props) {
  const params = await searchParams;
  const session = await getSession();
  if (session.kind === "active") redirect(homeFor(session.user.role));

  const demo = serverEnv().demo;
  const next = params.next ? safeNextPath(params.next, "") || undefined : undefined;
  return (
    <>
      <AuthHeading title="Sign in">
        New here?{" "}
        <Link
          href={next ? `/register?next=${encodeURIComponent(next)}` : "/register"}
          className="font-medium text-brand hover:underline"
        >
          Open an account
        </Link>
      </AuthHeading>
      <div className="mt-8">
        <SignInFlow portal="customer" next={next} expired={params.expired === "1"} />
      </div>
      {(demo.customer || demo.staff) && (
        <p className="mt-8 border-t border-rule pt-6 text-sm text-muted">
          Just looking around?{" "}
          <Link href="/demo" className="font-medium text-brand hover:underline">
            Try the live demo
          </Link>{" "}
          without an account.
        </p>
      )}
    </>
  );
}
