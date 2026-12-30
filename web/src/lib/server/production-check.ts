/**
 * Every secret that .env.example and compose.yaml ship with. The repository is public, so these
 * are known to everyone and must never be used on the live site.
 */
const EXAMPLE_VALUES = new Set([
  "change-me-please-123",
  "demo-password-123",
  "R65ZQY4SZD5MMEA4QUIZM3OBEJICGV6N",
  "local-proxy-secret-change-me",
  "local-events-secret-change-me",
]);

// The proxy secret is checked on every request, so it must be too long to guess.
const MIN_SHARED_SECRET_LENGTH = 32;

type Env = Record<string, string | undefined>;

const isExample = (value: string) => {
  const trimmed = value.trim();
  return EXAMPLE_VALUES.has(trimmed) || trimmed.toLowerCase().includes("change-me");
};

const isPublicHttps = (value: string | undefined) => {
  if (!value) return false;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !["localhost", "127.0.0.1", "[::1]"].includes(url.hostname);
  } catch {
    return false;
  }
};

/**
 * Everything that makes these settings unsafe for the live site, one readable line per problem.
 * Lines name the setting but never its value, so they can be logged safely.
 */
export function productionProblems(env: Env): string[] {
  const problems: string[] = [];

  for (const name of ["API_URL", "NOTIFICATIONS_URL"]) {
    if (!isPublicHttps(env[name])) problems.push(`${name} must be a public https:// address`);
  }

  const proxySecret = env.API_PROXY_SECRET ?? "";
  if (!proxySecret) problems.push("API_PROXY_SECRET is not set");
  else if (isExample(proxySecret))
    problems.push("API_PROXY_SECRET is still the example value from .env.example");
  else if (proxySecret.length < MIN_SHARED_SECRET_LENGTH)
    problems.push(`API_PROXY_SECRET must be at least ${MIN_SHARED_SECRET_LENGTH} characters`);

  if (env.SESSION_COOKIE_SECURE === "false") {
    problems.push("SESSION_COOKIE_SECURE must not be false, or sign-in cookies would travel unencrypted");
  }

  for (const name of ["DEMO_CUSTOMER_PASSWORD", "DEMO_STAFF_PASSWORD", "DEMO_STAFF_TOTP_SECRET"]) {
    const value = env[name];
    if (value && isExample(value)) problems.push(`${name} is still the example value from .env.example`);
  }

  return problems;
}

/** Throws when APP_ENV is production and the settings are unsafe, so the server never starts. */
export function assertSafeForProduction(env: Env = process.env) {
  if (env.APP_ENV?.trim().toLowerCase() !== "production") return;
  const problems = productionProblems(env);
  if (problems.length > 0) {
    throw new Error(
      `APP_ENV=production, but the web app is not safe to start:\n - ${problems.join("\n - ")}`,
    );
  }
}
