import { describe, expect, it } from "vitest";
import { assertSafeForProduction, productionProblems } from "./production-check";

const safe = {
  APP_ENV: "production",
  API_URL: "https://api.example.com",
  NOTIFICATIONS_URL: "https://notifications.example.com",
  API_PROXY_SECRET: "x".repeat(40),
  DEMO_CUSTOMER_PASSWORD: "a-real-demo-password",
  DEMO_STAFF_PASSWORD: "a-real-demo-password",
  DEMO_STAFF_TOTP_SECRET: "A-REAL-TOTP-SECRET",
};

describe("productionProblems", () => {
  it("accepts settings as they should look on the live site", () => {
    expect(productionProblems(safe)).toEqual([]);
  });

  it("refuses the example settings from the repository", () => {
    expect(
      productionProblems({
        API_URL: "http://localhost:8080",
        NOTIFICATIONS_URL: "http://localhost:8081",
        API_PROXY_SECRET: "local-proxy-secret-change-me",
        SESSION_COOKIE_SECURE: "false",
        DEMO_CUSTOMER_PASSWORD: "demo-password-123",
        DEMO_STAFF_PASSWORD: "demo-password-123",
        DEMO_STAFF_TOTP_SECRET: "R65ZQY4SZD5MMEA4QUIZM3OBEJICGV6N",
      }),
    ).toEqual([
      "API_URL must be a public https:// address",
      "NOTIFICATIONS_URL must be a public https:// address",
      "API_PROXY_SECRET is still the example value from .env.example",
      "SESSION_COOKIE_SECURE must not be false, or sign-in cookies would travel unencrypted",
      "DEMO_CUSTOMER_PASSWORD is still the example value from .env.example",
      "DEMO_STAFF_PASSWORD is still the example value from .env.example",
      "DEMO_STAFF_TOTP_SECRET is still the example value from .env.example",
    ]);
  });

  it("wants a proxy secret long enough to resist guessing", () => {
    expect(productionProblems({ ...safe, API_PROXY_SECRET: "short" })).toEqual([
      "API_PROXY_SECRET must be at least 32 characters",
    ]);
  });

  it("names the setting but never its value", () => {
    const [problem] = productionProblems({ ...safe, API_PROXY_SECRET: "my-secret-change-me" });
    expect(problem).toContain("API_PROXY_SECRET");
    expect(problem).not.toContain("my-secret");
  });
});

describe("assertSafeForProduction", () => {
  it("does nothing outside production, so local setups keep working", () => {
    expect(() => assertSafeForProduction({ API_PROXY_SECRET: "local-proxy-secret-change-me" })).not.toThrow();
  });

  it("stops the server in production when something is unsafe", () => {
    expect(() => assertSafeForProduction({ ...safe, API_PROXY_SECRET: "" })).toThrow(
      /API_PROXY_SECRET is not set/,
    );
  });
});
