import type { Metadata } from "next";
import { AuditView } from "@/components/staff/audit-view";

export const metadata: Metadata = { title: "Audit log" };

export default async function AuditPage({ searchParams }: { searchParams: Promise<{ targetId?: string }> }) {
  const { targetId } = await searchParams;
  return <AuditView initialTargetId={targetId} />;
}
