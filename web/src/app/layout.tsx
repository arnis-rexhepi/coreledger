import type { Metadata, Viewport } from "next";
import { Geist, Geist_Mono } from "next/font/google";
import { Providers } from "@/components/app/providers";
import { currentTheme } from "@/lib/server/theme";
import "./globals.css";

// Both are variable fonts, so one file each covers every weight the design uses.
const geistSans = Geist({
  subsets: ["latin"],
  variable: "--font-geist-sans",
  display: "swap",
});

const geistMono = Geist_Mono({
  subsets: ["latin"],
  variable: "--font-geist-mono",
  display: "swap",
});

export const metadata: Metadata = {
  title: { default: "CoreLedger", template: "%s · CoreLedger" },
  description:
    "A double-entry core banking ledger: accounts, transfers, statements and the controls behind them.",
  robots: { index: true, follow: true },
  // Opened from an iPhone home screen, the app gets its own window without Safari's bars.
  appleWebApp: { capable: true, title: "CoreLedger", statusBarStyle: "default" },
};

export const viewport: Viewport = {
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#ffffff" },
    { media: "(prefers-color-scheme: dark)", color: "#0b0d12" },
  ],
};

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  // Set on the server, so the page never flashes the wrong colours while loading.
  const theme = await currentTheme();
  return (
    <html
      lang="en"
      className={[geistSans.variable, geistMono.variable, theme === "system" ? "" : theme].join(" ").trim()}
    >
      <body>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
