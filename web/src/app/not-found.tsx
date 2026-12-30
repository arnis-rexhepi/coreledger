import Link from "next/link";
import { Logo } from "@/components/logo";
import { Button } from "@/components/ui/button";

export default function NotFound() {
  return (
    <div className="flex min-h-dvh flex-col items-center justify-center px-6 text-center">
      <Logo />
      <p className="mt-10 font-mono text-xs text-faint">404</p>
      <h1 className="mt-2 text-xl font-semibold tracking-tight">This page doesn&apos;t exist</h1>
      <p className="mt-1 text-sm text-muted">The link may be old, or the address mistyped.</p>
      <Button asChild variant="secondary" className="mt-6">
        <Link href="/">Back to the start</Link>
      </Button>
    </div>
  );
}
