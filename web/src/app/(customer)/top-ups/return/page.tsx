import type { Metadata } from "next";
import { TopUpReturnView } from "@/components/customer/top-up-return-view";

export const metadata: Metadata = { title: "Card top-up" };

/** Where Stripe sends the customer after the payment page. */
export default async function TopUpReturnPage({
  searchParams,
}: {
  searchParams: Promise<{ session_id?: string | string[] }>;
}) {
  const { session_id: sessionId } = await searchParams;
  return <TopUpReturnView sessionId={typeof sessionId === "string" ? sessionId : ""} />;
}
