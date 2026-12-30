import type { Metadata } from "next";
import { ScheduledView } from "@/components/customer/scheduled-view";

export const metadata: Metadata = { title: "Scheduled payments" };

export default function ScheduledPage() {
  return <ScheduledView />;
}
