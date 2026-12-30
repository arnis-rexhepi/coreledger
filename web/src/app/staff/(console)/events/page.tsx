import type { Metadata } from "next";
import { OutboxView } from "@/components/staff/outbox-view";

export const metadata: Metadata = { title: "Event outbox" };

export default function EventsPage() {
  return <OutboxView />;
}
