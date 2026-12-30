import { compactAccountNumber, formatAccountNumber, formatMoney, humanize } from "@/lib/format";

describe("formatMoney", () => {
  it("formats each currency with its own symbol", () => {
    expect(formatMoney({ amount: "1234.5", currency: "EUR" })).toBe("€1,234.50");
    expect(formatMoney({ amount: "0.99", currency: "USD" })).toBe("$0.99");
    expect(formatMoney({ amount: "10", currency: "GBP" })).toBe("£10.00");
  });

  it("shows a sign only when asked", () => {
    expect(formatMoney({ amount: "42.10", currency: "EUR" }, { signed: true })).toBe("+€42.10");
    expect(formatMoney({ amount: "-42.10", currency: "EUR" }, { signed: true })).toBe("-€42.10");
    expect(formatMoney({ amount: "0.00", currency: "EUR" }, { signed: true })).toBe("€0.00");
  });

  it("keeps every cent of very large balances", () => {
    expect(formatMoney({ amount: "90071992547409.93", currency: "USD" })).toBe("$90,071,992,547,409.93");
  });
});

describe("account numbers", () => {
  it("groups in fours and strips spaces back out", () => {
    expect(formatAccountNumber("CL5654004653472868 27")).toBe("CL56 5400 4653 4728 6827");
    expect(compactAccountNumber(" cl56 5400 4653 ")).toBe("CL5654004653");
  });
});

describe("humanize", () => {
  it("turns enum values into sentence case", () => {
    expect(humanize("PENDING_REVIEW")).toBe("Pending review");
    expect(humanize("FX")).toBe("FX");
  });
});
