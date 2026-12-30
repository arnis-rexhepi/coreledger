import { notFound } from "next/navigation";
import { appIcon } from "@/lib/server/app-icon";

// The icons listed in the web app manifest. They are drawn once, when the app is built.
const ICONS = {
  "icon-192.png": () => appIcon(192),
  "icon-512.png": () => appIcon(512),
  "icon-maskable-512.png": () => appIcon(512, { fullBleed: true }),
} as const;

export const dynamicParams = false;

export function generateStaticParams() {
  return Object.keys(ICONS).map((file) => ({ file }));
}

/** Serves one of the app icons as a PNG. */
export async function GET(_request: Request, context: RouteContext<"/icons/[file]">) {
  const { file } = await context.params;
  const draw = ICONS[file as keyof typeof ICONS];
  if (!draw) notFound();
  return draw();
}
