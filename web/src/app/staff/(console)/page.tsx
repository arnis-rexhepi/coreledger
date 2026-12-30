import type { Metadata } from "next";
import { OverviewView } from "@/components/staff/overview-view";

export const metadata: Metadata = { title: "Operations" };

export default function AdminHomePage() {
  return <OverviewView />;
}
