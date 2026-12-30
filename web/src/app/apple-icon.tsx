import { appIcon } from "@/lib/server/app-icon";

export const size = { width: 180, height: 180 };
export const contentType = "image/png";

/** The home screen icon for iPhone and iPad. iOS rounds the corners itself. */
export default function AppleIcon() {
  return appIcon(size.width, { fullBleed: true });
}
