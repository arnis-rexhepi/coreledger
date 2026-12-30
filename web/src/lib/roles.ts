import type { Role } from "@/lib/api/types";

/** True for both kinds of bank staff. */
export function isStaff(role: Role): boolean {
  return role === "OPERATOR" || role === "ADMIN";
}

/** Only admins may change accounts (freeze, close, limits); operators review and look things up. */
export function canChangeAccounts(role: Role): boolean {
  return role === "ADMIN";
}

export const ROLE_LABEL: Record<Role, string> = {
  CUSTOMER: "Customer",
  OPERATOR: "Operator",
  ADMIN: "Administrator",
};
