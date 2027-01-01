import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/logo";

/** A full-page message such as "page not found", with the logo and a way onward. */
export function StatusScreen({
  code,
  title,
  children,
  actions,
}: {
  code: string;
  title: string;
  children: ReactNode;
  actions: ReactNode;
}) {
  return (
    <div className="flex min-h-dvh flex-col bg-canvas">
      <header className="flex h-16 items-center px-6">
        <Link href="/" className="w-fit">
          <Logo />
        </Link>
      </header>
      <main className="flex flex-1 items-center justify-center px-6 pb-16">
        <div className="max-w-md text-center">
          <p className="figures text-6xl font-semibold tracking-[-0.04em] text-brand">{code}</p>
          <h1 className="mt-6 text-3xl font-semibold tracking-[-0.025em] text-balance">{title}</h1>
          <p className="mt-3 text-lg text-muted">{children}</p>
          <div className="mt-8 flex flex-wrap justify-center gap-3">{actions}</div>
        </div>
      </main>
    </div>
  );
}
