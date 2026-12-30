import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/logo";

/** A quiet page around a "pay me" link: just the brand, the request and a note that money is simulated. */
export default function PayLayout({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-dvh flex-col bg-canvas">
      <header className="flex h-16 items-center px-6">
        <Link href="/" className="w-fit">
          <Logo />
        </Link>
      </header>
      <main className="flex flex-1 items-start justify-center px-4 pt-6 pb-16 sm:items-center sm:pt-0">
        <div className="w-full max-w-md">{children}</div>
      </main>
      <footer className="px-6 pb-6 text-center text-xs text-muted">
        A demonstration bank. All money in CoreLedger is simulated.
      </footer>
    </div>
  );
}
