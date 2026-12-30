import type { Metadata } from "next";
import { SettingsView } from "@/components/settings/settings-view";
import { currentTheme } from "@/lib/server/theme";

export const metadata: Metadata = { title: "Settings" };

export default async function SettingsPage() {
  return <SettingsView theme={await currentTheme()} />;
}
