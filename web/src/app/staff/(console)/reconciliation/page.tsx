import type { Metadata } from "next";
import { ReconciliationView } from "@/components/staff/reconciliation-view";

export const metadata: Metadata = { title: "Reconciliation" };

export default function ReconciliationPage() {
  return <ReconciliationView />;
}
