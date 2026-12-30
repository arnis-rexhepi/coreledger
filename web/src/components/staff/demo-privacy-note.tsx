"use client";

import { Notice } from "@/components/states";
import { useMe } from "@/lib/queries";

/**
 * Shown only to the shared demo staff account, which every demo visitor can use. It explains why
 * people who signed up for real appear with a short name and a masked email.
 */
export function DemoPrivacyNote({ children }: { children: string }) {
  const me = useMe();
  if (!me.data?.demo) {
    return null;
  }
  return (
    <Notice title="Real customers stay private in the demo" className="mb-4">
      {children}
    </Notice>
  );
}
