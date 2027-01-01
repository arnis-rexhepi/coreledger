"use client";

import { createContext, useContext, type ReactNode } from "react";
// A type-only import, so none of the server code reaches the browser.
import type { SessionUser } from "@/lib/server/session";

const SessionContext = createContext<SessionUser | null>(null);

export function SessionProvider({ user, children }: { user: SessionUser; children: ReactNode }) {
  return <SessionContext.Provider value={user}>{children}</SessionContext.Provider>;
}

export function useSessionUser(): SessionUser {
  const user = useContext(SessionContext);
  if (!user) throw new Error("useSessionUser must be used inside a signed-in layout");
  return user;
}
