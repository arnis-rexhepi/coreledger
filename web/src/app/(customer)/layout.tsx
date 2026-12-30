import type { ReactNode } from "react";
import { AppShell } from "@/components/app/app-shell";
import { SessionProvider } from "@/components/app/session-context";
import { requireCustomer } from "@/lib/server/session";

/** Everything a customer sees once signed in. Staff are sent to the staff area instead. */
export default async function CustomerLayout({ children }: { children: ReactNode }) {
  const user = await requireCustomer();
  return (
    <SessionProvider user={user}>
      <AppShell variant="customer">{children}</AppShell>
    </SessionProvider>
  );
}
