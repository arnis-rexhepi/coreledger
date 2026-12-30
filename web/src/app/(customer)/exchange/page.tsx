import type { Metadata } from "next";
import { ExchangeView } from "@/components/customer/exchange-view";

export const metadata: Metadata = { title: "Exchange" };

export default function ExchangePage() {
  return <ExchangeView />;
}
