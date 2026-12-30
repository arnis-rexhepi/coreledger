import type { ReactNode } from "react";
import { AppShell } from "@/components/app/app-shell";
import { SessionProvider } from "@/components/app/session-context";
import { IdleSignOut } from "@/components/staff/idle-sign-out";
import { requireStaff } from "@/lib/server/session";

/** The staff console. Customers are sent to their own pages. */
export default async function StaffLayout({ children }: { children: ReactNode }) {
  const user = await requireStaff();
  return (
    <SessionProvider user={user}>
      <AppShell variant="staff">{children}</AppShell>
      <IdleSignOut />
    </SessionProvider>
  );
}
