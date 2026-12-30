// @vitest-environment node
import { totpCode } from "@/lib/server/totp";

// "12345678901234567890" in Base32: the secret used by the RFC 6238 test vectors.
const RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

describe("totpCode", () => {
  it("matches the published test vectors", () => {
    expect(totpCode(RFC_SECRET, new Date(59_000))).toBe("287082");
    expect(totpCode(RFC_SECRET, new Date(1_111_111_109_000))).toBe("081804");
    expect(totpCode(RFC_SECRET, new Date(2_000_000_000_000))).toBe("279037");
  });

  it("refuses secrets that are not Base32", () => {
    expect(() => totpCode("not base32!")).toThrow();
  });
});
