/** Fired in the browser when a request shows the API is not reachable, so the waking-up screen appears. */
export const API_UNAVAILABLE_EVENT = "coreledger:api-unavailable";

// Statuses the web server or a sleeping host answers with while the API is starting.
const STARTING_STATUSES = new Set([502, 503, 504]);

/** Tells the waking-up screen when an error means the API is asleep or starting. */
export function reportIfApiUnavailable(status: number) {
  if (STARTING_STATUSES.has(status) && typeof window !== "undefined") {
    window.dispatchEvent(new Event(API_UNAVAILABLE_EVENT));
  }
}

/** Whether the waking-up screen should cover the page (app screens) or sit at the bottom (public pages). */
export function wakeVariant(pathname: string): "overlay" | "banner" {
  const publicPage =
    ["/", "/security", "/developers", "/demo", "/login", "/register", "/staff/sign-in"].includes(pathname) ||
    pathname.startsWith("/legal/") ||
    pathname.startsWith("/pay/");
  return publicPage ? "banner" : "overlay";
}
