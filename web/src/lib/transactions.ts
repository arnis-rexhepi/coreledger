import type { Money, Party, Transaction } from "@/lib/api/types";
import { formatAccountNumber } from "@/lib/format";

/** How a transaction looks from the customer's side. */
export type TransactionView = {
  title: string;
  subtitle: string;
  direction: "in" | "out" | "between";
  /** The amount with a sign: negative when money left the customer. */
  signed: Money;
  /** For exchanges, the amount that arrived in the other currency. */
  received?: Money;
};

export function partyName(party: Party): string {
  if (party.holderName) return party.holderName;
  if (party.label) return party.label;
  return party.accountNumber ? formatAccountNumber(party.accountNumber) : "Unknown";
}

function negate(money: Money): Money {
  return { ...money, amount: money.amount.startsWith("-") ? money.amount.slice(1) : `-${money.amount}` };
}

/** The customer's own accounts, by id, with the names they gave them. */
export type MyAccounts = Map<string, string>;

/**
 * Describes a transaction from the point of view of the customer who owns `myAccounts`:
 * who it was with, and whether money came in or went out. The customer's own accounts are
 * called by their account names ("Main account"), everyone else by the holder's name.
 */
export function describeTransaction(transaction: Transaction, myAccounts: MyAccounts): TransactionView {
  const fromMine = transaction.source.accountId ? myAccounts.has(transaction.source.accountId) : false;
  const toMine = transaction.destination.accountId
    ? myAccounts.has(transaction.destination.accountId)
    : false;
  const description = transaction.description?.trim();
  const name = (party: Party) => (party.accountId && myAccounts.get(party.accountId)) || partyName(party);

  switch (transaction.type) {
    case "DEPOSIT":
      return {
        title: description || "Cash deposit",
        subtitle: `To ${name(transaction.destination)}`,
        direction: "in",
        signed: transaction.amount,
      };
    case "WITHDRAWAL":
      return {
        title: description || "Cash withdrawal",
        subtitle: `From ${name(transaction.source)}`,
        direction: "out",
        signed: negate(transaction.amount),
      };
    case "EXCHANGE":
      return {
        title:
          `Exchanged ${transaction.amount.currency} to ${transaction.counterAmount?.currency ?? ""}`.trim(),
        subtitle: transaction.exchangeRate ? `Rate ${transaction.exchangeRate}` : "Currency exchange",
        direction: "between",
        signed: negate(transaction.amount),
        received: transaction.counterAmount ?? undefined,
      };
    case "TRANSFER": {
      if (fromMine && toMine) {
        return {
          title: description || "Between your accounts",
          subtitle: `${name(transaction.source)} → ${name(transaction.destination)}`,
          direction: "between",
          signed: transaction.amount,
        };
      }
      if (fromMine) {
        return {
          title: partyName(transaction.destination),
          subtitle: description || "Transfer sent",
          direction: "out",
          signed: negate(transaction.amount),
        };
      }
      return {
        title: partyName(transaction.source),
        subtitle: description || "Transfer received",
        direction: "in",
        signed: transaction.amount,
      };
    }
  }
}
