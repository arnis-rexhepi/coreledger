import type { Metadata } from "next";
import Link from "next/link";
import { DemoPeople } from "@/components/site/demo-people";
import { PageIntro } from "@/components/site/page-intro";

export const metadata: Metadata = {
  title: "Live demo",
  description: "Try CoreLedger as a customer or as bank staff, with simulated money.",
};

/** Explains the demo and lets visitors in as one of two demo people. */
export default function DemoPage() {
  return (
    <div className="mx-auto max-w-6xl px-6 py-16 lg:py-24">
      <PageIntro title="See both sides of the bank">
        <p>
          Step in as a customer, or as the staff member who reviews their payments. Everything is real
          software running on simulated money, and the demo data is put back regularly.
        </p>
      </PageIntro>

      <div className="mt-14">
        <DemoPeople />
      </div>

      <p className="mt-10 text-sm text-muted">
        Prefer your own account?{" "}
        <Link href="/register" className="font-medium text-brand hover:underline">
          Open one in a minute
        </Link>
        . New accounts come with play money, so you can send, exchange and request money straight away.
      </p>
    </div>
  );
}
