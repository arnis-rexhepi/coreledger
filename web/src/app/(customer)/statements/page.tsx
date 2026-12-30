import type { Metadata } from "next";
import { StatementsView } from "@/components/customer/statements-view";

export const metadata: Metadata = { title: "Statements" };

export default async function StatementsPage({
  searchParams,
}: {
  searchParams: Promise<{ account?: string }>;
}) {
  const { account } = await searchParams;
  return <StatementsView initialAccount={account} />;
}
