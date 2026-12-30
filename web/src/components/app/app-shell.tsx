"use client";

import {
  ArrowLeftRight,
  ArrowUpRight,
  CalendarClock,
  FileText,
  HandCoins,
  LayoutGrid,
  ListChecks,
  LogOut,
  Menu,
  Radio,
  Scale,
  ScrollText,
  Settings,
  ShieldAlert,
  Users,
  X,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Dialog as DialogPrimitive } from "radix-ui";
import { useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { Logo } from "@/components/logo";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { useAdminOverview } from "@/lib/queries";
import { ROLE_LABEL } from "@/lib/roles";
import { cn } from "@/lib/utils";
import { NotificationBell } from "./notification-bell";
import { useSessionUser } from "./session-context";

type Variant = "customer" | "staff";

type NavItem = { href: string; label: string; icon: LucideIcon; badge?: "reviews" };
type NavSection = { label?: string; items: NavItem[] };

const CUSTOMER_NAV: NavSection[] = [
  {
    items: [
      { href: "/dashboard", label: "Overview", icon: LayoutGrid },
      { href: "/activity", label: "Activity", icon: ListChecks },
    ],
  },
  {
    label: "Move money",
    items: [
      { href: "/send", label: "Send money", icon: ArrowUpRight },
      { href: "/requests", label: "Request money", icon: HandCoins },
      { href: "/exchange", label: "Exchange", icon: ArrowLeftRight },
      { href: "/scheduled", label: "Scheduled", icon: CalendarClock },
    ],
  },
  { label: "Documents", items: [{ href: "/statements", label: "Statements", icon: FileText }] },
  { label: "Account", items: [{ href: "/settings", label: "Settings", icon: Settings }] },
];

const STAFF_NAV: NavSection[] = [
  {
    items: [
      { href: "/staff", label: "Overview", icon: LayoutGrid },
      { href: "/staff/reviews", label: "Review queue", icon: ShieldAlert, badge: "reviews" },
      { href: "/staff/customers", label: "Customers", icon: Users },
      { href: "/staff/transactions", label: "Transactions", icon: ListChecks },
    ],
  },
  {
    label: "Controls",
    items: [
      { href: "/staff/audit", label: "Audit log", icon: ScrollText },
      { href: "/staff/events", label: "Event outbox", icon: Radio },
      { href: "/staff/reconciliation", label: "Reconciliation", icon: Scale },
    ],
  },
  { label: "Account", items: [{ href: "/staff/settings", label: "Settings", icon: Settings }] },
];

function isActive(pathname: string, href: string) {
  if (href === "/staff" || href === "/dashboard") return pathname === href;
  return pathname === href || pathname.startsWith(`${href}/`);
}

/** Pending-review count for the staff sidebar, refreshed every half minute. */
function ReviewCount() {
  const { data } = useAdminOverview({ refetchInterval: 30_000 });
  if (!data?.pendingReviews) return null;
  return (
    <span className="figures ml-auto rounded-sm bg-warning-soft px-1.5 text-[0.6875rem] leading-[1.125rem] font-semibold text-warning">
      {data.pendingReviews}
    </span>
  );
}

function Navigation({
  sections,
  dark,
  onNavigate,
}: {
  sections: NavSection[];
  dark: boolean;
  onNavigate?: () => void;
}) {
  const pathname = usePathname();
  return (
    <nav className="flex flex-col gap-5" aria-label="Main">
      {sections.map((section, index) => (
        <div key={section.label ?? index}>
          {section.label && (
            <p
              className={cn(
                "mb-1.5 px-2.5 text-[0.6875rem] font-medium tracking-wide uppercase",
                dark ? "text-white/40" : "text-faint",
              )}
            >
              {section.label}
            </p>
          )}
          <ul className="flex flex-col gap-px">
            {section.items.map((item) => {
              const active = isActive(pathname, item.href);
              const Icon = item.icon;
              return (
                <li key={item.href}>
                  <Link
                    // Routes are listed above, so the string is always a known page.
                    href={item.href as never}
                    onClick={onNavigate}
                    aria-current={active ? "page" : undefined}
                    className={cn(
                      "flex h-8 items-center gap-2.5 rounded-md px-2.5 text-[0.8125rem] transition-colors",
                      dark
                        ? active
                          ? "bg-white/10 font-medium text-white"
                          : "text-white/65 hover:bg-white/5 hover:text-white"
                        : active
                          ? "bg-surface font-medium text-ink shadow-card ring-1 ring-rule"
                          : "text-ink-soft hover:bg-surface/70 hover:text-ink",
                    )}
                  >
                    <Icon
                      className={cn(
                        "size-4",
                        dark
                          ? active
                            ? "text-mint"
                            : "text-white/40"
                          : active
                            ? "text-brand"
                            : "text-faint",
                      )}
                      aria-hidden="true"
                    />
                    {item.label}
                    {item.badge === "reviews" && <ReviewCount />}
                  </Link>
                </li>
              );
            })}
          </ul>
        </div>
      ))}
    </nav>
  );
}

function initials(name: string) {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join("");
}

function UserMenu({ variant }: { variant: Variant }) {
  const user = useSessionUser();
  const queryClient = useQueryClient();
  const router = useRouter();
  const [signingOut, setSigningOut] = useState(false);
  const dark = variant === "staff";

  async function signOut() {
    setSigningOut(true);
    await fetch("/api/session/logout", { method: "POST" }).catch(() => undefined);
    // Drop every cached balance and transaction before leaving the signed-in area.
    queryClient.clear();
    router.replace(variant === "staff" ? "/staff/sign-in" : "/login");
    router.refresh();
  }

  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        className={cn(
          "flex w-full cursor-pointer items-center gap-2.5 rounded-md p-1.5 text-left transition-colors outline-none focus-visible:ring-2 focus-visible:ring-ring",
          dark ? "hover:bg-white/5" : "hover:bg-surface/70",
        )}
      >
        <span
          className={cn(
            "flex size-7 shrink-0 items-center justify-center rounded-full text-[0.6875rem] font-semibold",
            dark ? "bg-white text-night" : "bg-ink text-surface",
          )}
        >
          {initials(user.name) || "?"}
        </span>
        <span className="min-w-0 flex-1">
          <span
            className={cn("block truncate text-[0.8125rem] font-medium", dark ? "text-white" : "text-ink")}
          >
            {user.name}
          </span>
          <span className={cn("block truncate text-xs", dark ? "text-white/50" : "text-muted")}>
            {variant === "staff" ? ROLE_LABEL[user.role] : user.email}
          </span>
        </span>
      </DropdownMenuTrigger>
      <DropdownMenuContent side="top" align="start" className="w-[var(--radix-dropdown-menu-trigger-width)]">
        <DropdownMenuLabel>
          <span className="block text-xs text-muted">Signed in as</span>
          <span className="block truncate text-[0.8125rem] font-medium">{user.email}</span>
        </DropdownMenuLabel>
        <DropdownMenuSeparator />
        <DropdownMenuItem asChild>
          <Link href={variant === "staff" ? "/staff/settings" : "/settings"}>
            <Settings />
            Settings
          </Link>
        </DropdownMenuItem>
        <DropdownMenuItem onSelect={signOut} disabled={signingOut}>
          <LogOut />
          {signingOut ? "Signing out…" : "Sign out"}
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

function SidebarContents({ variant, onNavigate }: { variant: Variant; onNavigate?: () => void }) {
  const dark = variant === "staff";
  return (
    <>
      <div className="flex h-14 items-center gap-2 px-4">
        <Link href={dark ? "/staff" : "/dashboard"} onClick={onNavigate}>
          <Logo tone={dark ? "dark" : "light"} />
        </Link>
        {dark && (
          <span className="rounded-sm border border-white/20 px-1.5 text-[0.625rem] leading-4 font-semibold tracking-wide text-white/60 uppercase">
            Ops
          </span>
        )}
        {!dark && (
          <span className="ml-auto hidden lg:block">
            <NotificationBell />
          </span>
        )}
      </div>
      <div className="flex-1 overflow-y-auto px-3 py-4">
        <Navigation sections={dark ? STAFF_NAV : CUSTOMER_NAV} dark={dark} onNavigate={onNavigate} />
      </div>
      <div className={cn("border-t p-2", dark ? "border-white/10" : "border-rule")}>
        <UserMenu variant={variant} />
      </div>
    </>
  );
}

/** The signed-in layout: a fixed sidebar on desktop, a top bar with a slide-out menu on phones. */
export function AppShell({ variant, children }: { variant: Variant; children: ReactNode }) {
  const [menuOpen, setMenuOpen] = useState(false);
  const dark = variant === "staff";
  // The staff console gets a dark sidebar, so it is never mistaken for the customer app.
  const panel = dark ? "bg-night text-white" : "bg-canvas";

  return (
    <div className="min-h-dvh">
      <aside
        className={cn(
          "fixed inset-y-0 left-0 z-30 hidden w-60 flex-col border-r lg:flex",
          panel,
          dark ? "border-white/10" : "border-rule",
        )}
      >
        <SidebarContents variant={variant} />
      </aside>

      <div
        className={cn(
          "sticky top-0 z-30 flex h-14 items-center justify-between border-b px-4 backdrop-blur lg:hidden",
          dark ? "border-white/10 bg-night" : "border-rule bg-canvas/95",
        )}
      >
        <Logo tone={dark ? "dark" : "light"} />
        <div className="flex items-center gap-1">
          {!dark && <NotificationBell />}
          <DialogPrimitive.Root open={menuOpen} onOpenChange={setMenuOpen}>
            <DialogPrimitive.Trigger
              className={cn(
                "rounded-md p-2",
                dark ? "text-white/70 hover:bg-white/10" : "text-ink-soft hover:bg-sunken",
              )}
              aria-label="Open menu"
            >
              <Menu className="size-5" />
            </DialogPrimitive.Trigger>
            <DialogPrimitive.Portal>
              <DialogPrimitive.Overlay className="fixed inset-0 z-40 bg-black/45 data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=open]:animate-in data-[state=open]:fade-in-0" />
              <DialogPrimitive.Content
                className={cn(
                  "fixed inset-y-0 left-0 z-50 flex w-72 max-w-[85vw] flex-col shadow-pop duration-200 data-[state=closed]:animate-out data-[state=closed]:slide-out-to-left data-[state=open]:animate-in data-[state=open]:slide-in-from-left",
                  panel,
                )}
              >
                <DialogPrimitive.Title className="sr-only">Menu</DialogPrimitive.Title>
                <DialogPrimitive.Description className="sr-only">Main navigation</DialogPrimitive.Description>
                <DialogPrimitive.Close
                  className={cn(
                    "absolute top-3.5 right-3 rounded-md p-1.5",
                    dark ? "text-white/60 hover:bg-white/10" : "text-muted hover:bg-sunken",
                  )}
                  aria-label="Close menu"
                >
                  <X className="size-4" />
                </DialogPrimitive.Close>
                <SidebarContents variant={variant} onNavigate={() => setMenuOpen(false)} />
              </DialogPrimitive.Content>
            </DialogPrimitive.Portal>
          </DialogPrimitive.Root>
        </div>
      </div>

      <main className="lg:pl-60">
        <div className="mx-auto w-full max-w-6xl px-4 py-6 sm:px-6 sm:py-8 lg:px-10 lg:py-10">{children}</div>
      </main>
    </div>
  );
}
