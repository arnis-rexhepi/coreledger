import type { Metadata } from "next";
import { RequestsView } from "@/components/customer/requests-view";

export const metadata: Metadata = { title: "Request money" };

export default function RequestsPage() {
  return <RequestsView />;
}
