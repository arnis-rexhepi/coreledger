import { NETWORK_ERROR, toApiError } from "@/lib/api/errors";

/**
 * The notification inbox comes from the notification service, which is not part of the ledger
 * API's OpenAPI document, so its two small types are written out here.
 */
export type InboxItem = { id: string; subject: string; body: string; createdAt: string; read: boolean };
export type Inbox = { items: InboxItem[]; unreadCount: number };

async function call(path: string, init?: RequestInit): Promise<Response> {
  let response: Response;
  try {
    response = await fetch(path, { credentials: "same-origin", ...init });
  } catch {
    throw NETWORK_ERROR;
  }
  if (!response.ok) throw toApiError(response.status, await response.json().catch(() => null));
  return response;
}

export async function fetchInbox(): Promise<Inbox> {
  return (await call("/api/v1/notifications?limit=20")).json() as Promise<Inbox>;
}

export async function markNotificationRead(id: string): Promise<void> {
  await call(`/api/v1/notifications/${encodeURIComponent(id)}/read`, { method: "POST" });
}

export async function markAllNotificationsRead(): Promise<void> {
  await call("/api/v1/notifications/read-all", { method: "POST" });
}
