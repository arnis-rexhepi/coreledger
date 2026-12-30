import { presetRange } from "@/lib/dates";

describe("presetRange", () => {
  const now = new Date(2026, 2, 15, 10, 30); // 15 March 2026, local time

  it("covers this month up to today", () => {
    expect(presetRange("this-month", now)).toEqual({ from: "2026-03-01", to: "2026-03-15" });
  });

  it("covers the whole of last month", () => {
    expect(presetRange("last-month", now)).toEqual({ from: "2026-02-01", to: "2026-02-28" });
  });

  it("counts 90 days including today", () => {
    expect(presetRange("last-90", now)).toEqual({ from: "2025-12-16", to: "2026-03-15" });
  });

  it("covers the year so far", () => {
    expect(presetRange("this-year", now)).toEqual({ from: "2026-01-01", to: "2026-03-15" });
  });
});
