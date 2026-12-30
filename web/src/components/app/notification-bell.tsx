"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Bell } from "lucide-react";
import { Popover } from "radix-ui";
import { keys, useNotifications } from "@/lib/queries";
import { formatRelative } from "@/lib/format";
import { markAllNotificationsRead, markNotificationRead, type Inbox } from "@/lib/notifications";
import { cn } from "@/lib/utils";

/**
 * The customer's inbox: a bell with the unread count, opening a short list of recent messages.
 * Messages are written by the notification service when money moves.
 */
export function NotificationBell({ tone = "light" }: { tone?: "light" | "dark" }) {
  const queryClient = useQueryClient();
  const inbox = useNotifications();
  const unread = inbox.data?.unreadCount ?? 0;

  // Mark as read right away in the cache, so the badge doesn't lag behind the click.
  const markOne = useMutation({
    mutationFn: markNotificationRead,
    onMutate: (id) =>
      queryClient.setQueryData<Inbox>(keys.notifications, (old) =>
        old
          ? {
              items: old.items.map((item) => (item.id === id ? { ...item, read: true } : item)),
              unreadCount: Math.max(
                0,
                old.unreadCount - (old.items.some((i) => i.id === id && !i.read) ? 1 : 0),
              ),
            }
          : old,
      ),
    onSettled: () => queryClient.invalidateQueries({ queryKey: keys.notifications }),
  });
  const markAll = useMutation({
    mutationFn: markAllNotificationsRead,
    onMutate: () =>
      queryClient.setQueryData<Inbox>(keys.notifications, (old) =>
        old ? { items: old.items.map((item) => ({ ...item, read: true })), unreadCount: 0 } : old,
      ),
    onSettled: () => queryClient.invalidateQueries({ queryKey: keys.notifications }),
  });

  return (
    <Popover.Root>
      <Popover.Trigger
        aria-label={unread ? `Notifications, ${unread} unread` : "Notifications"}
        className={cn(
          "relative flex size-8 cursor-pointer items-center justify-center rounded-md transition-colors outline-none focus-visible:ring-2 focus-visible:ring-ring",
          tone === "dark" ? "text-white/70 hover:bg-white/10" : "text-ink-soft hover:bg-sunken",
        )}
      >
        <Bell className="size-4" aria-hidden="true" />
        {unread > 0 && (
          <span className="figures absolute -top-0.5 -right-0.5 min-w-4 rounded-full bg-brand px-1 text-center text-[0.625rem] leading-4 font-semibold text-brand-ink">
            {unread > 9 ? "9+" : unread}
          </span>
        )}
      </Popover.Trigger>
      <Popover.Portal>
        <Popover.Content
          align="end"
          sideOffset={8}
          collisionPadding={12}
          className="z-50 w-[22rem] max-w-[calc(100vw-24px)] rounded-lg border border-rule bg-surface shadow-pop data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=open]:animate-in data-[state=open]:fade-in-0"
        >
          <div className="flex items-center justify-between border-b border-rule px-4 py-3">
            <p className="text-[0.8125rem] font-semibold">Notifications</p>
            {unread > 0 && (
              <button
                type="button"
                onClick={() => markAll.mutate()}
                className="cursor-pointer text-xs font-medium text-brand hover:underline"
              >
                Mark all as read
              </button>
            )}
          </div>
          <div className="max-h-[26rem] overflow-y-auto">
            {inbox.isPending && <p className="px-4 py-8 text-center text-[0.8125rem] text-muted">Loading…</p>}
            {inbox.isError && (
              <p className="px-4 py-8 text-center text-[0.8125rem] text-muted">
                Notifications can&apos;t be loaded right now.
              </p>
            )}
            {inbox.data && inbox.data.items.length === 0 && (
              <div className="px-4 py-10 text-center">
                <p className="text-[0.8125rem] font-medium">You&apos;re all caught up</p>
                <p className="mt-1 text-xs text-muted">Payments in and out will show up here.</p>
              </div>
            )}
            <ul>
              {inbox.data?.items.map((item) => (
                <li key={item.id} className="border-b border-rule last:border-b-0">
                  <button
                    type="button"
                    onClick={() => !item.read && markOne.mutate(item.id)}
                    className={cn(
                      "flex w-full gap-3 px-4 py-3 text-left transition-colors hover:bg-sunken/60",
                      item.read ? "cursor-default" : "cursor-pointer",
                    )}
                  >
                    <span
                      className={cn(
                        "mt-1.5 size-1.5 shrink-0 rounded-full",
                        item.read ? "bg-transparent" : "bg-brand",
                      )}
                      aria-hidden="true"
                    />
                    <span className="min-w-0 flex-1">
                      <span className="flex items-baseline justify-between gap-3">
                        <span
                          className={cn(
                            "text-[0.8125rem]",
                            item.read ? "text-ink-soft" : "font-medium text-ink",
                          )}
                        >
                          {item.subject}
                        </span>
                        <span className="shrink-0 text-2xs text-faint">{formatRelative(item.createdAt)}</span>
                      </span>
                      <span className="mt-0.5 block text-xs leading-relaxed text-muted">{item.body}</span>
                      {!item.read && <span className="sr-only">Unread. Select to mark as read.</span>}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          </div>
        </Popover.Content>
      </Popover.Portal>
    </Popover.Root>
  );
}
