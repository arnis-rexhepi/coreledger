// @vitest-environment node
import { expiresSoon, safeNextPath } from "@/lib/server/session";

function token(payload: Record<string, unknown>) {
  const encode = (value: object) => Buffer.from(JSON.stringify(value)).toString("base64url");
  return `${encode({ alg: "none" })}.${encode(payload)}.`;
}

describe("safeNextPath", () => {
  it("allows paths inside the app", () => {
    expect(safeNextPath("/accounts/123?tab=activity", "/dashboard")).toBe("/accounts/123?tab=activity");
  });

  it.each([null, "", "https://evil.example", "//evil.example", "/\\evil.example", "/api/session/logout"])(
    "sends %j to the fallback instead",
    (next) => {
      expect(safeNextPath(next, "/dashboard")).toBe("/dashboard");
    },
  );
});

describe("expiresSoon", () => {
  const now = Math.floor(Date.now() / 1000);

  it("is false for a token with plenty of time left", () => {
    expect(expiresSoon(token({ exp: now + 600 }))).toBe(false);
  });

  it("is true close to expiry, after it, or for a malformed token", () => {
    expect(expiresSoon(token({ exp: now + 10 }))).toBe(true);
    expect(expiresSoon(token({ exp: now - 10 }))).toBe(true);
    expect(expiresSoon(token({}))).toBe(true);
    expect(expiresSoon("not-a-token")).toBe(true);
  });
});
