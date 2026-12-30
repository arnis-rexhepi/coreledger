import type { MetadataRoute } from "next";

/**
 * Lets phones and desktop browsers install CoreLedger like an app: its own icon, its own window
 * and no browser address bar. Shortcuts appear when the icon is long-pressed.
 */
export default function manifest(): MetadataRoute.Manifest {
  return {
    id: "/dashboard",
    name: "CoreLedger",
    short_name: "CoreLedger",
    description: "A demo bank with simulated money: accounts, transfers, payment links and statements.",
    start_url: "/dashboard",
    scope: "/",
    display: "standalone",
    background_color: "#f6f7f4",
    theme_color: "#f6f7f4",
    categories: ["finance"],
    icons: [
      { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/icons/icon-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
    shortcuts: [
      { name: "Send money", url: "/send" },
      { name: "Request money", url: "/requests" },
    ],
  };
}
