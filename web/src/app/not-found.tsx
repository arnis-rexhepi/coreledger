import Link from "next/link";
import { StatusScreen } from "@/components/status-screen";
import { Button } from "@/components/ui/button";

/** Shown for any address that doesn't match a page. */
export default function NotFound() {
  return (
    <StatusScreen
      code="404"
      title="This page doesn't exist"
      actions={
        <>
          <Button asChild>
            <Link href="/">Back to the start</Link>
          </Button>
          <Button asChild variant="secondary">
            <Link href="/demo">Try the live demo</Link>
          </Button>
        </>
      }
    >
      The link may be old, or the address mistyped.
    </StatusScreen>
  );
}
