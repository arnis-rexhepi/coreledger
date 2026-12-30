import "server-only";
import { z } from "zod";

const schema = z.object({
  API_URL: z.url().default("http://localhost:8080"),
  NOTIFICATIONS_URL: z.url().default("http://localhost:8081"),
  JWT_ISSUER: z.string().min(1).default("coreledger"),
  // Shared with the API, so it believes the visitor IP we pass on (used for rate limits and the audit log).
  API_PROXY_SECRET: z.string().optional(),
  SESSION_COOKIE_SECURE: z.enum(["true", "false"]).optional(),
  DEMO_CUSTOMER_EMAIL: z.string().optional(),
  DEMO_CUSTOMER_PASSWORD: z.string().optional(),
  DEMO_STAFF_EMAIL: z.string().optional(),
  DEMO_STAFF_PASSWORD: z.string().optional(),
  DEMO_STAFF_TOTP_SECRET: z.string().optional(),
  API_DOCS_URL: z.url().optional(),
});

export type ServerEnv = {
  apiUrl: string;
  notificationsUrl: string;
  jwtIssuer: string;
  proxySecret?: string;
  secureCookies: boolean;
  demo: { customer?: Credentials; staff?: Credentials & { totpSecret: string } };
  apiDocsUrl?: string;
};

type Credentials = { email: string; password: string };

let cached: ServerEnv | undefined;

const trimSlash = (url: string) => url.replace(/\/$/, "");

/**
 * Server settings, read once from environment variables. Read lazily (not at import time) so
 * `next build` works without them.
 */
export function serverEnv(): ServerEnv {
  if (cached) return cached;
  const raw = schema.parse(process.env);
  const credentials = (email?: string, password?: string) =>
    email && password ? { email, password } : undefined;
  const staff = credentials(raw.DEMO_STAFF_EMAIL, raw.DEMO_STAFF_PASSWORD);
  cached = {
    apiUrl: trimSlash(raw.API_URL),
    notificationsUrl: trimSlash(raw.NOTIFICATIONS_URL),
    jwtIssuer: raw.JWT_ISSUER,
    proxySecret: raw.API_PROXY_SECRET || undefined,
    // Secure cookies by default in production; local http needs them off.
    secureCookies: raw.SESSION_COOKIE_SECURE
      ? raw.SESSION_COOKIE_SECURE === "true"
      : process.env.NODE_ENV === "production",
    demo: {
      customer: credentials(raw.DEMO_CUSTOMER_EMAIL, raw.DEMO_CUSTOMER_PASSWORD),
      // Staff always sign in with a two-factor code, so the demo operator needs its secret too.
      staff:
        staff && raw.DEMO_STAFF_TOTP_SECRET
          ? { ...staff, totpSecret: raw.DEMO_STAFF_TOTP_SECRET }
          : undefined,
    },
    apiDocsUrl: raw.API_DOCS_URL ?? `${trimSlash(raw.API_URL)}/swagger-ui.html`,
  };
  return cached;
}
