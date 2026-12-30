import type { Metadata } from "next";
import { SendView } from "@/components/customer/send-view";

export const metadata: Metadata = { title: "Send money" };

export default async function SendPage({ searchParams }: { searchParams: Promise<{ from?: string }> }) {
  const { from } = await searchParams;
  return <SendView initialFrom={from} />;
}
