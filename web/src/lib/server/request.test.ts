// @vitest-environment node
import { NextRequest } from "next/server";
import { isSameOrigin } from "@/lib/server/request";

function request(headers: Record<string, string>) {
  return new NextRequest("http://bank.example/api/v1/transfers", { method: "POST", headers });
}

describe("isSameOrigin", () => {
  it("accepts requests from the app's own pages", () => {
    expect(isSameOrigin(request({ origin: "http://bank.example", host: "bank.example" }))).toBe(true);
  });

  it("uses the forwarded host behind a proxy", () => {
    expect(
      isSameOrigin(
        request({ origin: "https://bank.example", host: "web:3000", "x-forwarded-host": "bank.example" }),
      ),
    ).toBe(true);
  });

  it("rejects requests from other websites", () => {
    expect(isSameOrigin(request({ origin: "https://evil.example", host: "bank.example" }))).toBe(false);
    expect(isSameOrigin(request({ origin: "null", host: "bank.example" }))).toBe(false);
    expect(isSameOrigin(request({ "sec-fetch-site": "cross-site", host: "bank.example" }))).toBe(false);
  });
});
