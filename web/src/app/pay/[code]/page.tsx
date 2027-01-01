import type { Metadata } from "next";
import { headers } from "next/headers";
import Link from "next/link";
import { notFound, redirect } from "next/navigation";
import { PayRequestForm } from "@/components/customer/pay-request-form";
import { Amount } from "@/components/money";
import { Button } from "@/components/ui/button";
import type { PublicPaymentRequest } from "@/lib/api/types";
import { formatDate, initials } from "@/lib/format";
import { isStaff } from "@/lib/roles";
import { clientFromHeaders } from "@/lib/server/request";
import { getSession } from "@/lib/server/session";
import { readJson, upstream } from "@/lib/server/upstream";

export const metadata: Metadata = {
  title: "Payment request",
  // A link is meant for the people it was sent to, not for search engines.
  robots: { index: false, follow: false },
};

type Props = { params: Promise<{ code: string }> };

const CLOSED_TEXT = {
  PAID: "This request has already been paid.",
  CANCELLED: "The person who sent this link has cancelled it.",
  EXPIRED: "This link has expired. Ask for a new one if you still need to pay.",
} as const;

/** What someone sees when they open a "pay me" link: who is asking, how much, and a way to pay. */
export default async function PayPage({ params }: Props) {
  const { code } = await params;
  if (!/^[A-Za-z0-9_-]{16,64}$/.test(code)) notFound();
  const path = `/pay/${code}`;

  const response = await upstream(
    `/api/v1/payment-requests/public/${code}`,
    {},
    { client: clientFromHeaders(await headers()) },
  );
  if (response.status === 404) notFound();
  if (!response.ok) throw new Error(`Payment request could not be loaded (${response.status})`);
  const request = (await readJson(response)) as PublicPaymentRequest;

  const session = await getSession();
  if (session.kind === "expired") redirect(`/api/session/refresh?next=${encodeURIComponent(path)}`);

  return (
    <section className="rounded-xl border border-rule bg-surface shadow-pop">
      <div className="border-b border-rule px-6 py-8 text-center sm:px-8">
        <span
          className="mx-auto flex size-12 items-center justify-center rounded-full bg-brand-soft text-sm font-semibold text-brand"
          aria-hidden="true"
        >
          {initials(request.requesterName)}
        </span>
        <p className="mt-4 text-muted">{request.requesterName} is asking for</p>
        <Amount
          value={request.amount}
          className="mt-2 block text-5xl leading-none font-semibold tracking-[-0.03em]"
        />
        {request.note && <p className="mt-4 text-ink-soft">&ldquo;{request.note}&rdquo;</p>}
      </div>
      <div className="px-6 py-6 sm:px-8">
        {request.status !== "OPEN" ? (
          <p className="text-center text-sm text-muted">{CLOSED_TEXT[request.status]}</p>
        ) : session.kind === "anonymous" ? (
          <div className="space-y-3 text-center">
            <p className="text-sm text-muted">Sign in to pay from your CoreLedger account.</p>
            <Button asChild size="lg" className="w-full">
              <Link href={`/login?next=${encodeURIComponent(path)}`}>Sign in to pay</Link>
            </Button>
            <Button asChild variant="secondary" size="lg" className="w-full">
              <Link href={`/register?next=${encodeURIComponent(path)}`}>Open an account</Link>
            </Button>
            <p className="text-xs text-muted">The link works until {formatDate(request.expiresAt)}.</p>
          </div>
        ) : isStaff(session.user.role) ? (
          <p className="text-center text-sm text-muted">
            You&apos;re signed in as bank staff. Staff accounts can&apos;t make payments.
          </p>
        ) : (
          <PayRequestForm code={request.code} amount={request.amount} />
        )}
      </div>
    </section>
  );
}
