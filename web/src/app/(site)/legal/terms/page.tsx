import type { Metadata } from "next";
import { PageIntro, Prose } from "@/components/site/page-intro";

export const metadata: Metadata = { title: "Terms" };

/** The ground rules for using the demonstration. */
export default function TermsPage() {
  return (
    <div className="mx-auto max-w-6xl px-6 py-16 lg:py-20">
      <PageIntro eyebrow="Legal" title="Terms of use" />
      <div className="mt-10">
        <Prose>
          <p>CoreLedger is a demonstration of banking software. By using it you agree to the points below.</p>
          <h2>Not a bank</h2>
          <p>
            CoreLedger is not a bank, holds no licence and moves no real money. Balances, exchange rates and
            payments are simulated. Nothing here is financial advice.
          </p>
          <h2>Use it fairly</h2>
          <ul>
            <li>Don&apos;t enter real card numbers, bank details or other sensitive personal data.</li>
            <li>Don&apos;t try to break, overload or get around the security of the service.</li>
            <li>Don&apos;t use it to impersonate other people.</li>
          </ul>
          <h2>No guarantees</h2>
          <p>
            The service is provided as it is. It may be unavailable, and data may be reset or removed at any
            time without notice.
          </p>
        </Prose>
      </div>
    </div>
  );
}
