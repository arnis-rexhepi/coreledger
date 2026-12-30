import { afterEach, describe, expect, it, vi } from "vitest";
import { API_UNAVAILABLE_EVENT, reportIfApiUnavailable, wakeVariant } from "./wake";

describe("wakeVariant", () => {
  it("covers app screens, which can't work without the API", () => {
    expect(wakeVariant("/dashboard")).toBe("overlay");
    expect(wakeVariant("/staff/reviews")).toBe("overlay");
  });

  it("only shows a small note on public pages, which still read fine", () => {
    for (const path of ["/", "/demo", "/login", "/staff/sign-in", "/legal/privacy", "/pay/abc"]) {
      expect(wakeVariant(path)).toBe("banner");
    }
  });
});

describe("reportIfApiUnavailable", () => {
  afterEach(() => vi.restoreAllMocks());

  it("announces gateway errors, which is how a starting server answers", () => {
    const listener = vi.fn();
    window.addEventListener(API_UNAVAILABLE_EVENT, listener);
    reportIfApiUnavailable(503);
    reportIfApiUnavailable(504);
    window.removeEventListener(API_UNAVAILABLE_EVENT, listener);
    expect(listener).toHaveBeenCalledTimes(2);
  });

  it("ignores ordinary errors such as a rejected payment", () => {
    const listener = vi.fn();
    window.addEventListener(API_UNAVAILABLE_EVENT, listener);
    reportIfApiUnavailable(400);
    reportIfApiUnavailable(500);
    window.removeEventListener(API_UNAVAILABLE_EVENT, listener);
    expect(listener).not.toHaveBeenCalled();
  });
});
