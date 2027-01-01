import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { AuthHeading } from "@/components/auth/auth-heading";
import { SignInFlow } from "@/components/auth/sign-in-flow";
import { Logo } from "@/components/logo";
import { getSession, homeFor, safeNextPath } from "@/lib/server/session";

export const metadata: Metadata = { title: "Staff sign-in", robots: { index: false, follow: false } };

type Props = { searchParams: Promise<{ next?: string; expired?: string; idle?: string }> };

/**
 * Sign-in for bank staff, kept apart from the customer sign-in: its own address, its own look,
 * and a two-factor code on every sign-in.
 */
export default async function StaffSignInPage({ searchParams }: Props) {
  const params = await searchParams;
  const session = await getSession();
  if (session.kind === "active") redirect(homeFor(session.user.role));

  const next = params.next ? safeNextPath(params.next, "") : "";
  return (
    <div className="flex min-h-dvh flex-col bg-night-deep px-6 py-8 text-white">
      <header className="mx-auto flex w-full max-w-5xl items-center gap-2">
        <Logo tone="dark" />
        <span className="ml-1 rounded-sm border border-white/20 px-1.5 text-[0.625rem] leading-4 font-semibold tracking-wide text-white/60 uppercase">
          Operations
        </span>
      </header>

      <main className="flex flex-1 items-center justify-center py-10">
        <div className="w-full max-w-md">
          <div className="rounded-xl bg-surface p-8 text-ink shadow-pop">
            <AuthHeading title="Staff sign-in">
              For CoreLedger employees. All activity is recorded.
            </AuthHeading>
            <div className="mt-8">
              <SignInFlow
                portal="staff"
                next={next.startsWith("/staff") ? next : undefined}
                expired={params.expired === "1"}
                idle={params.idle === "1"}
              />
            </div>
          </div>
          <p className="mt-6 text-center text-sm text-white/50">
            Not staff?{" "}
            <Link href="/login" className="font-medium text-white/75 hover:text-white">
              Customer sign-in
            </Link>
          </p>
        </div>
      </main>

      <footer className="mx-auto w-full max-w-5xl text-xs text-white/40">
        Unauthorised access is prohibited. Sessions end after 15 minutes without activity.
      </footer>
    </div>
  );
}
