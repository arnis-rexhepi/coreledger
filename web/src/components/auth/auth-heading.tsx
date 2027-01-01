import type { ReactNode } from "react";

/** The title above a sign-in or sign-up form, with a short line under it. */
export function AuthHeading({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <h1 className="text-3xl font-semibold tracking-[-0.025em]">{title}</h1>
      <p className="mt-2 text-muted">{children}</p>
    </div>
  );
}
