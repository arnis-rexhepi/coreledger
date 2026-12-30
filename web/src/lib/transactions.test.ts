import type { Party, Transaction } from "@/lib/api/types";
import { describeTransaction, partyName } from "@/lib/transactions";

const ana: Party = {
  accountId: "a1",
  accountNumber: "CL1111",
  holderName: "Ana Lopez",
  label: "Main account",
};
const anaSavings: Party = {
  accountId: "a2",
  accountNumber: "CL2222",
  holderName: "Ana Lopez",
  label: "Savings",
};
const ben: Party = { accountId: "b1", accountNumber: "CL3333", holderName: "Ben Carter", label: null };
const cash: Party = { accountId: null, accountNumber: null, holderName: null, label: "Cash" };

const mine = new Map([
  ["a1", "Main account"],
  ["a2", "Savings"],
]);

function transaction(overrides: Partial<Transaction>): Transaction {
  return {
    id: "t1",
    type: "TRANSFER",
    status: "COMPLETED",
    amount: { amount: "25.00", currency: "EUR" },
    counterAmount: null,
    exchangeRate: null,
    source: ana,
    destination: ben,
    description: null,
    flagReason: null,
    reviewNote: null,
    createdAt: "2026-03-15T10:00:00Z",
    completedAt: "2026-03-15T10:00:00Z",
    reviewedAt: null,
    ...overrides,
  };
}

describe("describeTransaction", () => {
  it("shows money sent to someone else as going out, under their name", () => {
    const view = describeTransaction(transaction({ description: "Dinner" }), mine);
    expect(view).toMatchObject({ title: "Ben Carter", subtitle: "Dinner", direction: "out" });
    expect(view.signed.amount).toBe("-25.00");
  });

  it("shows money received as coming in", () => {
    const view = describeTransaction(transaction({ source: ben, destination: ana }), mine);
    expect(view).toMatchObject({ title: "Ben Carter", subtitle: "Transfer received", direction: "in" });
    expect(view.signed.amount).toBe("25.00");
  });

  it("names both of the customer's own accounts for a move between them", () => {
    const view = describeTransaction(transaction({ destination: anaSavings }), mine);
    expect(view).toMatchObject({
      title: "Between your accounts",
      subtitle: "Main account → Savings",
      direction: "between",
    });
  });

  it("describes cash deposits and withdrawals", () => {
    expect(
      describeTransaction(transaction({ type: "DEPOSIT", source: cash, destination: ana }), mine),
    ).toMatchObject({ title: "Cash deposit", subtitle: "To Main account", direction: "in" });
    const withdrawal = describeTransaction(
      transaction({ type: "WITHDRAWAL", source: ana, destination: cash }),
      mine,
    );
    expect(withdrawal).toMatchObject({
      title: "Cash withdrawal",
      subtitle: "From Main account",
      direction: "out",
    });
    expect(withdrawal.signed.amount).toBe("-25.00");
  });

  it("shows both currencies for an exchange", () => {
    const view = describeTransaction(
      transaction({
        type: "EXCHANGE",
        destination: anaSavings,
        counterAmount: { amount: "27.10", currency: "USD" },
        exchangeRate: "1.084",
      }),
      mine,
    );
    expect(view).toMatchObject({ title: "Exchanged EUR to USD", subtitle: "Rate 1.084" });
    expect(view.received).toEqual({ amount: "27.10", currency: "USD" });
  });
});

describe("partyName", () => {
  it("falls back from holder name to label to account number", () => {
    expect(partyName(ben)).toBe("Ben Carter");
    expect(partyName(cash)).toBe("Cash");
    expect(partyName({ accountId: "x", accountNumber: "CL12345678", holderName: null, label: null })).toBe(
      "CL12 3456 78",
    );
  });
});
