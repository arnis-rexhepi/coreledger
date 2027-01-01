import type { Route } from "next";
import Link from "next/link";
import { Logo } from "@/components/logo";
import { ThemeSwitcher } from "@/components/theme-switcher";
import { currentTheme } from "@/lib/server/theme";

const COLUMNS: { title: string; links: { href: Route; label: string }[] }[] = [
  {
    title: "Product",
    links: [
      { href: "/demo", label: "Live demo" },
      { href: "/register", label: "Open an account" },
      { href: "/login", label: "Sign in" },
    ],
  },
  {
    title: "How it works",
    links: [
      { href: "/security", label: "Security" },
      { href: "/developers", label: "Developers" },
    ],
  },
  {
    title: "Legal",
    links: [
      { href: "/legal/privacy", label: "Privacy" },
      { href: "/legal/terms", label: "Terms" },
    ],
  },
];

/** The footer of the public website. */
export async function SiteFooter() {
  const theme = await currentTheme();
  return (
    <footer className="border-t border-rule bg-canvas">
      <div className="mx-auto grid max-w-6xl gap-10 px-6 py-12 sm:grid-cols-2 lg:grid-cols-[2fr_1fr_1fr_1fr]">
        <div className="max-w-xs">
          <Logo />
          <p className="mt-3 text-sm leading-relaxed text-muted">
            A double-entry banking ledger with transfers, currency exchange, fraud review and a full audit
            trail. A demonstration system: no real money is held or moved.
          </p>
        </div>
        {COLUMNS.map((column) => (
          <div key={column.title}>
            <p className="text-xs font-semibold text-ink">{column.title}</p>
            <ul className="mt-3 space-y-2">
              {column.links.map((link) => (
                <li key={link.href}>
                  <Link href={link.href} className="text-sm text-muted hover:text-ink">
                    {link.label}
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
      <div className="border-t border-rule">
        <div className="mx-auto flex max-w-6xl flex-col gap-3 px-6 py-5 text-xs text-faint sm:flex-row sm:items-center sm:justify-between">
          <span>© CoreLedger. Not a licensed bank.</span>
          <div className="flex items-center gap-5">
            <Link href="/staff/sign-in" className="hover:text-muted">
              Staff sign-in
            </Link>
            <ThemeSwitcher initial={theme} />
          </div>
        </div>
      </div>
    </footer>
  );
}
