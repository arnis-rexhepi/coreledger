import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { SignInFlow } from "@/components/auth/sign-in-flow";
import { LogoMark } from "@/components/logo";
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
        <LogoMark />
        <span className="text-[0.9375rem] font-semibold tracking-tight">CoreLedger</span>
        <span className="rounded-sm border border-white/20 px-1.5 text-[0.625rem] leading-4 font-semibold tracking-wide text-white/60 uppercase">
          Operations
        </span>
      </header>

      <main className="flex flex-1 items-center justify-center py-10">
        <div className="w-full max-w-[24rem]">
          <div className="rounded-xl bg-surface p-7 text-ink shadow-pop">
            <h1 className="text-lg font-semibold tracking-tight">Staff sign-in</h1>
            <p className="mt-1 text-[0.8125rem] text-muted">
              For CoreLedger employees. All activity is recorded.
            </p>
            <div className="mt-6">
              <SignInFlow
                portal="staff"
                next={next.startsWith("/staff") ? next : undefined}
                expired={params.expired === "1"}
                idle={params.idle === "1"}
              />
            </div>
          </div>
          <p className="mt-6 text-center text-xs text-white/45">
            Not staff?{" "}
            <Link href="/login" className="font-medium text-white/75 hover:text-white">
              Customer sign-in
            </Link>
          </p>
        </div>
      </main>

      <footer className="mx-auto w-full max-w-5xl text-xs text-white/35">
        Unauthorised access is prohibited. Sessions end after 15 minutes without activity.
      </footer>
    </div>
  );
}
