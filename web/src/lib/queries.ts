"use client";

import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { api, unwrap } from "@/lib/api/client";
import type { AuditAction, TransactionStatus, TransactionType } from "@/lib/api/types";
import { fetchInbox } from "@/lib/notifications";

/**
 * Cache keys. Mutations invalidate by prefix: after money moves, everything under "accounts"
 * and "transactions" is refetched.
 */
export const keys = {
  accounts: ["accounts"] as const,
  account: (id: string) => ["accounts", id] as const,
  activity: (id: string, page: number, filters: ActivityFilters = {}) =>
    ["accounts", id, "activity", page, filters] as const,
  balanceHistory: (id: string, days: number) => ["accounts", id, "history", days] as const,
  transactions: (page: number) => ["transactions", page] as const,
  transaction: (id: string) => ["transactions", "detail", id] as const,
  scheduled: ["scheduled"] as const,
  currencies: ["currencies"] as const,
  quote: (from: string, to: string, amount: string) => ["quote", from, to, amount] as const,
  lookup: (number: string) => ["lookup", number] as const,
  me: ["me"] as const,
  sessions: ["me", "sessions"] as const,
  notifications: ["notifications"] as const,
  payees: ["payees"] as const,
  recentRecipients: ["payees", "recent"] as const,
  paymentRequests: ["payment-requests"] as const,
  topUpOptions: ["top-ups", "options"] as const,
  topUp: (sessionId: string) => ["top-ups", sessionId] as const,
  admin: {
    all: ["admin"] as const,
    overview: ["admin", "overview"] as const,
    customers: (search: string, page: number) => ["admin", "customers", search, page] as const,
    customer: (id: string) => ["admin", "customer", id] as const,
    reviews: (page: number) => ["admin", "reviews", page] as const,
    transactions: (status: string, page: number) => ["admin", "transactions", status, page] as const,
    audit: (filters: object, page: number) => ["admin", "audit", filters, page] as const,
    outbox: (page: number) => ["admin", "outbox", page] as const,
    reconciliation: ["admin", "reconciliation"] as const,
  },
};

export function useAccounts() {
  return useQuery({
    queryKey: keys.accounts,
    queryFn: () => unwrap(api.GET("/api/v1/accounts")),
  });
}

export function useAccount(id: string) {
  return useQuery({
    queryKey: keys.account(id),
    queryFn: () => unwrap(api.GET("/api/v1/accounts/{id}", { params: { path: { id } } })),
  });
}

/** Optional filters for an account's activity list. */
export type ActivityFilters = { q?: string; direction?: "ALL" | "IN" | "OUT"; type?: TransactionType };

export function useActivity(id: string, page: number, size = 20, filters: ActivityFilters = {}) {
  return useQuery({
    queryKey: keys.activity(id, page, filters),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/accounts/{id}/activity", {
          params: { path: { id }, query: { page, size, ...filters, q: filters.q || undefined } },
        }),
      ),
    placeholderData: keepPreviousData,
  });
}

export function useMe() {
  return useQuery({ queryKey: keys.me, queryFn: () => unwrap(api.GET("/api/v1/me")) });
}

export function useSessions() {
  return useQuery({ queryKey: keys.sessions, queryFn: () => unwrap(api.GET("/api/v1/me/sessions")) });
}

/** The inbox, refreshed every half minute while the page is open. */
export function useNotifications() {
  return useQuery({
    queryKey: keys.notifications,
    queryFn: fetchInbox,
    refetchInterval: 30_000,
    // The inbox is a nice-to-have: if the notification service is down, the bell just stays quiet.
    retry: 1,
  });
}

export function useBalanceHistory(id: string, days: number) {
  return useQuery({
    queryKey: keys.balanceHistory(id, days),
    queryFn: () =>
      unwrap(api.GET("/api/v1/accounts/{id}/balance-history", { params: { path: { id }, query: { days } } })),
    placeholderData: keepPreviousData,
  });
}

export function useTransactions(page: number, size = 20) {
  return useQuery({
    queryKey: keys.transactions(page),
    queryFn: () => unwrap(api.GET("/api/v1/transactions", { params: { query: { page, size } } })),
    placeholderData: keepPreviousData,
  });
}

export function useTransaction(id: string | null) {
  return useQuery({
    queryKey: keys.transaction(id ?? ""),
    queryFn: () => unwrap(api.GET("/api/v1/transactions/{id}", { params: { path: { id: id! } } })),
    enabled: id !== null,
  });
}

export function useScheduledTransfers() {
  return useQuery({
    queryKey: keys.scheduled,
    queryFn: () => unwrap(api.GET("/api/v1/scheduled-transfers")),
  });
}

export function useCurrencies() {
  return useQuery({
    queryKey: keys.currencies,
    queryFn: () => unwrap(api.GET("/api/v1/currencies")),
    staleTime: Infinity,
  });
}

/** A live exchange quote. Only runs once all three inputs are filled in and valid. */
export function useQuote(from: string | undefined, to: string | undefined, amount: string | null) {
  return useQuery({
    queryKey: keys.quote(from ?? "", to ?? "", amount ?? ""),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/exchange-rates/quote", {
          params: { query: { from: from!, to: to!, amount: amount! } },
        }),
      ),
    enabled: Boolean(from && to && amount && from !== to),
    staleTime: 60_000,
    placeholderData: keepPreviousData,
  });
}

/** Looks up who owns an account number, so the sender can check the name before paying. */
export function useAccountLookup(number: string) {
  return useQuery({
    queryKey: keys.lookup(number),
    queryFn: () => unwrap(api.GET("/api/v1/accounts/lookup", { params: { query: { number } } })),
    enabled: number.length >= 20,
    staleTime: 60_000,
    retry: false,
  });
}

export function useAdminOverview(options: { refetchInterval?: number } = {}) {
  return useQuery({
    queryKey: keys.admin.overview,
    queryFn: () => unwrap(api.GET("/api/v1/admin/overview")),
    refetchInterval: options.refetchInterval,
  });
}

export function useAdminCustomers(search: string, page: number) {
  return useQuery({
    queryKey: keys.admin.customers(search, page),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/admin/customers", {
          params: { query: { search: search || undefined, page, size: 20 } },
        }),
      ),
    placeholderData: keepPreviousData,
  });
}

export function useAdminCustomer(id: string) {
  return useQuery({
    queryKey: keys.admin.customer(id),
    queryFn: () => unwrap(api.GET("/api/v1/admin/customers/{id}", { params: { path: { id } } })),
  });
}

export function useReviewQueue(page: number) {
  return useQuery({
    queryKey: keys.admin.reviews(page),
    queryFn: () => unwrap(api.GET("/api/v1/admin/reviews", { params: { query: { page, size: 20 } } })),
    placeholderData: keepPreviousData,
  });
}

export function useAdminTransactions(status: TransactionStatus | "ALL", page: number) {
  return useQuery({
    queryKey: keys.admin.transactions(status, page),
    queryFn: () =>
      unwrap(
        api.GET("/api/v1/admin/transactions", {
          params: { query: { status: status === "ALL" ? undefined : status, page, size: 25 } },
        }),
      ),
    placeholderData: keepPreviousData,
  });
}

export type AuditFilters = { action?: AuditAction; targetId?: string };

export function useAuditLog(filters: AuditFilters, page: number) {
  return useQuery({
    queryKey: keys.admin.audit(filters, page),
    queryFn: () =>
      unwrap(api.GET("/api/v1/admin/audit-log", { params: { query: { ...filters, page, size: 25 } } })),
    placeholderData: keepPreviousData,
  });
}

export function useOutbox(page: number) {
  return useQuery({
    queryKey: keys.admin.outbox(page),
    queryFn: () => unwrap(api.GET("/api/v1/admin/outbox", { params: { query: { page, size: 25 } } })),
    placeholderData: keepPreviousData,
    // The relay publishes within a second; polling shows rows moving from pending to sent.
    refetchInterval: 4_000,
  });
}

export function useReconciliationRuns() {
  return useQuery({
    queryKey: keys.admin.reconciliation,
    queryFn: () => unwrap(api.GET("/api/v1/admin/reconciliation")),
  });
}

/** Saved contacts, sorted by nickname. */
export function usePayees() {
  return useQuery({ queryKey: keys.payees, queryFn: () => unwrap(api.GET("/api/v1/payees")) });
}

/** People paid recently who aren't saved as contacts yet. */
export function useRecentRecipients() {
  return useQuery({
    queryKey: keys.recentRecipients,
    queryFn: () => unwrap(api.GET("/api/v1/payees/recent")),
  });
}

/** The customer's own "pay me" links, newest first. */
export function usePaymentRequests() {
  return useQuery({
    queryKey: keys.paymentRequests,
    queryFn: () => unwrap(api.GET("/api/v1/payment-requests")),
  });
}

/** Whether card top-ups are switched on, and the allowed amounts. Rarely changes, so cached for long. */
export function useTopUpOptions() {
  return useQuery({
    queryKey: keys.topUpOptions,
    queryFn: () => unwrap(api.GET("/api/v1/top-ups/options")),
    staleTime: 10 * 60_000,
  });
}
