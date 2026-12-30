import { NextResponse, type NextRequest } from "next/server";

const CUSTOMER_PAGES = [
  "/dashboard",
  "/accounts",
  "/send",
  "/requests",
  "/exchange",
  "/scheduled",
  "/statements",
  "/activity",
  "/settings",
];

function under(pathname: string, prefix: string) {
  return pathname === prefix || pathname.startsWith(`${prefix}/`);
}

/**
 * Runs before every page. A quick, optimistic check: visitors with no session cookie at all are
 * sent to the right sign-in page (staff have their own). The real checks happen in each section's
 * layout and, above all, in the API. It also passes the current path to layouts so they can send
 * people back after signing in.
 */
export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const hasSession = request.cookies
    .getAll()
    .some(({ name }) => /(^|__Host-)cl_(session|refresh)$/.test(name));

  const staffPage = under(pathname, "/staff") && !under(pathname, "/staff/sign-in");
  const customerPage = CUSTOMER_PAGES.some((prefix) => under(pathname, prefix));
  if ((staffPage || customerPage) && !hasSession) {
    const signIn = new URL(staffPage ? "/staff/sign-in" : "/login", request.url);
    signIn.searchParams.set("next", `${pathname}${search}`);
    return NextResponse.redirect(signIn);
  }

  const headers = new Headers(request.headers);
  headers.set("x-pathname", `${pathname}${search}`);
  return NextResponse.next({ request: { headers } });
}

export const config = {
  // Skip API routes, Next.js internals and static files.
  matcher: [
    "/((?!api|_next/static|_next/image|favicon.ico|icon.svg|.*\\.(?:png|jpg|svg|webp|ico|txt|xml)$).*)",
  ],
};
