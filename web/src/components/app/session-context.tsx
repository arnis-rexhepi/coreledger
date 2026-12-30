"use client";

import { createContext, useContext, type ReactNode } from "react";
import type { Role } from "@/lib/api/types";

/** What the browser knows about the signed-in user. Read from the verified token on the server. */
export type ClientSessionUser = { id: string; email: string; name: string; role: Role };

const SessionContext = createContext<ClientSessionUser | null>(null);

export function SessionProvider({ user, children }: { user: ClientSessionUser; children: ReactNode }) {
  return <SessionContext.Provider value={user}>{children}</SessionContext.Provider>;
}

export function useSessionUser(): ClientSessionUser {
  const user = useContext(SessionContext);
  if (!user) throw new Error("useSessionUser must be used inside a signed-in layout");
  return user;
}
