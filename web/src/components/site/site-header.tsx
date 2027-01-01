import Link from "next/link";
import { Logo } from "@/components/logo";
import { Button } from "@/components/ui/button";
import { getSession, homeFor } from "@/lib/server/session";
import { SiteMenu, SiteNav } from "./site-nav";

const SITE_LINKS = [
  { href: "/#product", label: "Product" },
  { href: "/security", label: "Security" },
  { href: "/developers", label: "Developers" },
  { href: "/demo", label: "Live demo" },
] as const;

/** The top bar of the public website. Shows "Open the app" instead of sign-in when signed in. */
export async function SiteHeader() {
  const session = await getSession();
  const signedIn = session.kind === "active";

  return (
    <header className="sticky top-0 z-30 border-b border-rule bg-surface/90 backdrop-blur">
      <div className="mx-auto flex h-16 max-w-6xl items-center gap-8 px-6">
        <Link href="/" aria-label="CoreLedger home">
          <Logo />
        </Link>
        <SiteNav links={SITE_LINKS} />
        <div className="ml-auto flex items-center gap-2">
          {signedIn ? (
            <Button asChild>
              <Link href={homeFor(session.user.role)}>Open the app</Link>
            </Button>
          ) : (
            <>
              <Button asChild variant="ghost" className="hidden sm:inline-flex">
                <Link href="/login">Sign in</Link>
              </Button>
              <Button asChild>
                <Link href="/register">Open an account</Link>
              </Button>
            </>
          )}
          <SiteMenu links={signedIn ? SITE_LINKS : [...SITE_LINKS, { href: "/login", label: "Sign in" }]} />
        </div>
      </div>
    </header>
  );
}
