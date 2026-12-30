import { fromMinor, isNegative, normalizeAmount, sumAmounts, toMinor } from "@/lib/money";

describe("normalizeAmount", () => {
  it.each([
    ["12", "12.00"],
    ["12.5", "12.50"],
    [" 1,250.75 ", "1250.75"],
    ["0007.10", "7.10"],
  ])("turns %j into %j", (input, expected) => {
    expect(normalizeAmount(input)).toBe(expected);
  });

  it.each(["", "0", "0.00", "-5", "1.234", "1e3", "abc", "12.", "1234567890123"])("rejects %j", (input) => {
    expect(normalizeAmount(input)).toBeNull();
  });
});

describe("minor units", () => {
  it("converts both ways without floating-point drift", () => {
    expect(toMinor("0.10") + toMinor("0.20")).toBe(30n);
    expect(fromMinor(toMinor("0.10") + toMinor("0.20"))).toBe("0.30");
  });

  it("keeps the sign", () => {
    expect(toMinor("-12.34")).toBe(-1234n);
    expect(fromMinor(-5n)).toBe("-0.05");
    expect(isNegative("-0.01")).toBe(true);
    expect(isNegative("0.00")).toBe(false);
  });

  it("handles amounts far beyond Number's safe range", () => {
    expect(fromMinor(toMinor("99999999999999999.99") + 1n)).toBe("100000000000000000.00");
  });

  it("adds a list of amounts exactly", () => {
    expect(sumAmounts(["19.99", "0.01", "-5.00"])).toBe("15.00");
    expect(sumAmounts([])).toBe("0.00");
  });
});
