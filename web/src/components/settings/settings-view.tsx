"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Laptop, ShieldCheck, ShieldOff } from "lucide-react";
import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import { CodeInput } from "@/components/auth/code-input";
import { QrCode } from "@/components/auth/qr-code";
import { DetailList, PageHeader, Panel } from "@/components/layout-parts";
import { ErrorState, FormError, Notice, RowsSkeleton } from "@/components/states";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogClose, DialogContent, DialogFooter } from "@/components/ui/dialog";
import { Field } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { ThemeSwitcher } from "@/components/theme-switcher";
import { Skeleton } from "@/components/ui/skeleton";
import { api, unwrap } from "@/lib/api/client";
import type { ApiError } from "@/lib/api/errors";
import type { TwoFactorSetup, User } from "@/lib/api/types";
import { formatDate, formatRelative } from "@/lib/format";
import { keys, useMe, useSessions } from "@/lib/queries";
import { isStaff, ROLE_LABEL } from "@/lib/roles";
import type { Theme } from "@/lib/theme";
import { describeDevice } from "@/lib/user-agent";
import { InstallAppPanel } from "./install-app";

const MIN_PASSWORD = 12;

/** Name change. The new name is in the next session token, so the page reloads through a refresh. */
function ProfilePanel({ user }: { user: User }) {
  const [name, setName] = useState(user.fullName);
  const save = useMutation<User, ApiError>({
    mutationFn: () => unwrap(api.PATCH("/api/v1/me", { body: { fullName: name.trim() } })),
    onSuccess: () => {
      toast.success("Name updated");
      // The refresh route issues a new token with the new name, then comes back to this page.
      const refresh = new URL("/api/session/refresh", window.location.origin);
      refresh.searchParams.set("next", window.location.pathname);
      window.location.assign(refresh.href);
    },
  });
  const unchanged = name.trim() === user.fullName || name.trim().length < 2;

  return (
    <Panel
      title="Profile"
      description={
        isStaff(user.role)
          ? "How your name appears in the audit log and on reviews."
          : "How your name appears on statements and to people you pay."
      }
    >
      <form
        className="space-y-4 p-5"
        onSubmit={(event) => {
          event.preventDefault();
          save.mutate();
        }}
      >
        <Field label="Full name" error={save.error?.fieldMessage("fullName")}>
          <Input
            value={name}
            onChange={(event) => setName(event.target.value)}
            autoComplete="name"
            maxLength={120}
          />
        </Field>
        <DetailList
          items={[
            { label: "Email", value: user.email },
            { label: "Role", value: ROLE_LABEL[user.role] },
            { label: "Member since", value: formatDate(user.createdAt) },
          ]}
        />
        {save.error && !save.error.fieldMessage("fullName") && <FormError error={save.error} />}
        <div className="flex justify-end">
          {!user.demo && (
            <Button type="submit" loading={save.isPending} disabled={unchanged || save.isPending}>
              Save name
            </Button>
          )}
        </div>
      </form>
    </Panel>
  );
}

function PasswordPanel() {
  const queryClient = useQueryClient();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const change = useMutation<{ sessions: number }, ApiError>({
    mutationFn: () =>
      unwrap(api.PUT("/api/v1/me/password", { body: { currentPassword: current, newPassword: next } })),
    onSuccess: (result) => {
      setCurrent("");
      setNext("");
      setRepeat("");
      toast.success(
        result.sessions > 0
          ? `Password changed. ${result.sessions} other ${result.sessions === 1 ? "device was" : "devices were"} signed out.`
          : "Password changed",
      );
      void queryClient.invalidateQueries({ queryKey: keys.sessions });
    },
  });
  const tooShort = next.length > 0 && next.length < MIN_PASSWORD;
  const mismatch = repeat.length > 0 && repeat !== next;

  return (
    <Panel title="Password" description="Changing it signs you out everywhere else.">
      <form
        className="space-y-4 p-5"
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          change.mutate();
        }}
      >
        <Field label="Current password" error={change.error?.fieldMessage("currentPassword")}>
          <Input
            type="password"
            autoComplete="current-password"
            value={current}
            onChange={(event) => setCurrent(event.target.value)}
          />
        </Field>
        <Field
          label="New password"
          hint={`At least ${MIN_PASSWORD} characters. A short sentence works well.`}
          error={
            tooShort ? `Use at least ${MIN_PASSWORD} characters.` : change.error?.fieldMessage("newPassword")
          }
        >
          <Input
            type="password"
            autoComplete="new-password"
            value={next}
            onChange={(event) => setNext(event.target.value)}
          />
        </Field>
        <Field label="Repeat new password" error={mismatch ? "The passwords don't match." : undefined}>
          <Input
            type="password"
            autoComplete="new-password"
            value={repeat}
            onChange={(event) => setRepeat(event.target.value)}
          />
        </Field>
        {change.error && !change.error.fieldErrors.length && <FormError error={change.error} />}
        <div className="flex justify-end">
          <Button
            type="submit"
            loading={change.isPending}
            disabled={!current || next.length < MIN_PASSWORD || next !== repeat || change.isPending}
          >
            Change password
          </Button>
        </div>
      </form>
    </Panel>
  );
}

/** Turning on two-factor: show the QR code, then confirm with a first code. */
function EnableTwoFactorDialog({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const queryClient = useQueryClient();
  const [setup, setSetup] = useState<TwoFactorSetup | null>(null);
  const [code, setCode] = useState("");
  const start = useMutation<TwoFactorSetup, ApiError>({
    mutationFn: () => unwrap(api.POST("/api/v1/me/two-factor/setup")),
    onSuccess: setSetup,
  });
  const confirm = useMutation<User, ApiError>({
    mutationFn: () => unwrap(api.POST("/api/v1/me/two-factor/enable", { body: { code } })),
    onSuccess: (user) => {
      queryClient.setQueryData(keys.me, user);
      toast.success("Two-factor sign-in is on");
      onOpenChange(false);
    },
    onError: () => setCode(""),
  });

  function handleOpenChange(next: boolean) {
    if (next && !setup && !start.isPending) start.mutate();
    if (!next) {
      setSetup(null);
      setCode("");
      confirm.reset();
    }
    onOpenChange(next);
  }

  return (
    <Dialog open={open} onOpenChange={handleOpenChange}>
      <DialogContent
        title="Turn on two-factor sign-in"
        description="Scan the code with an authenticator app, then enter the 6 digits it shows."
        onOpenAutoFocus={(event) => {
          event.preventDefault();
          if (!setup && !start.isPending) start.mutate();
        }}
      >
        {start.isPending && <Skeleton className="mx-auto size-40" />}
        {start.error && <FormError error={start.error} />}
        {setup && (
          <form
            className="space-y-5"
            onSubmit={(event) => {
              event.preventDefault();
              confirm.mutate();
            }}
          >
            <div className="flex items-start gap-4">
              <QrCode
                value={setup.otpauthUri}
                label="QR code for your authenticator app"
                className="size-36 shrink-0 rounded-md border border-rule"
              />
              <div className="min-w-0 space-y-1.5 text-xs text-muted">
                <p>Can&apos;t scan? Enter this key in the app:</p>
                <p className="font-mono text-[0.8125rem] leading-relaxed break-all text-ink">
                  {setup.secret.match(/.{1,4}/g)?.join(" ")}
                </p>
              </div>
            </div>
            <Field label="6-digit code">
              <CodeInput value={code} onChange={setCode} autoFocus />
            </Field>
            <FormError error={confirm.error} />
            <DialogFooter>
              <DialogClose asChild>
                <Button variant="secondary">Cancel</Button>
              </DialogClose>
              <Button
                type="submit"
                loading={confirm.isPending}
                disabled={code.length !== 6 || confirm.isPending}
              >
                Turn on
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}

function DisableTwoFactorDialog({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const queryClient = useQueryClient();
  const [password, setPassword] = useState("");
  const [code, setCode] = useState("");
  const disable = useMutation<User, ApiError>({
    mutationFn: () => unwrap(api.POST("/api/v1/me/two-factor/disable", { body: { password, code } })),
    onSuccess: (user) => {
      queryClient.setQueryData(keys.me, user);
      toast.success("Two-factor sign-in is off");
      onOpenChange(false);
    },
  });

  return (
    <Dialog
      open={open}
      onOpenChange={(next) => {
        if (!next) {
          setPassword("");
          setCode("");
          disable.reset();
        }
        onOpenChange(next);
      }}
    >
      <DialogContent
        size="sm"
        title="Turn off two-factor sign-in?"
        description="Your account will be protected by your password alone."
      >
        <form
          className="space-y-4"
          onSubmit={(event) => {
            event.preventDefault();
            disable.mutate();
          }}
        >
          <Field label="Password" error={disable.error?.fieldMessage("password")}>
            <Input
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
          </Field>
          <Field label="Code from your app">
            <CodeInput value={code} onChange={setCode} />
          </Field>
          {disable.error && !disable.error.fieldMessage("password") && <FormError error={disable.error} />}
          <DialogFooter>
            <DialogClose asChild>
              <Button variant="secondary">Keep it on</Button>
            </DialogClose>
            <Button
              type="submit"
              variant="danger"
              loading={disable.isPending}
              disabled={!password || code.length !== 6 || disable.isPending}
            >
              Turn off
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function TwoFactorPanel({ user }: { user: User }) {
  const [enabling, setEnabling] = useState(false);
  const [disabling, setDisabling] = useState(false);
  const required = isStaff(user.role);
  const locked = required || user.demo;

  return (
    <Panel title="Two-factor sign-in" description="A code from your phone on top of your password.">
      <div className="flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-3">
          {user.twoFactorEnabled ? (
            <ShieldCheck className="mt-0.5 size-5 shrink-0 text-credit" aria-hidden="true" />
          ) : (
            <ShieldOff className="mt-0.5 size-5 shrink-0 text-faint" aria-hidden="true" />
          )}
          <div>
            <p className="text-[0.8125rem] font-medium">
              {user.twoFactorEnabled ? "On" : "Off"}
              {required && <span className="font-normal text-muted"> · required for staff</span>}
            </p>
            <p className="mt-0.5 text-xs text-muted">
              {user.twoFactorEnabled
                ? "You'll be asked for a code from your authenticator app each time you sign in."
                : "Even if someone learns your password, they can't sign in without your phone."}
            </p>
          </div>
        </div>
        {!locked &&
          (user.twoFactorEnabled ? (
            <Button variant="danger-outline" onClick={() => setDisabling(true)}>
              Turn off
            </Button>
          ) : (
            <Button onClick={() => setEnabling(true)}>Turn on</Button>
          ))}
      </div>
      <EnableTwoFactorDialog open={enabling} onOpenChange={setEnabling} />
      <DisableTwoFactorDialog open={disabling} onOpenChange={setDisabling} />
    </Panel>
  );
}

function SessionsPanel({ demo }: { demo: boolean }) {
  const queryClient = useQueryClient();
  const sessions = useSessions();
  const refresh = () => queryClient.invalidateQueries({ queryKey: keys.sessions });
  const revoke = useMutation<unknown, ApiError, string>({
    mutationFn: (id) => unwrap(api.DELETE("/api/v1/me/sessions/{id}", { params: { path: { id } } })),
    onSuccess: () => {
      toast.success("Device signed out");
      void refresh();
    },
    onError: (error) => toast.error(error.message),
  });
  const others = useMutation<{ sessions: number }, ApiError>({
    mutationFn: () => unwrap(api.POST("/api/v1/me/sessions/sign-out-others")),
    onSuccess: (result) => {
      toast.success(
        result.sessions
          ? `Signed out ${result.sessions} other ${result.sessions === 1 ? "device" : "devices"}`
          : "No other devices",
      );
      void refresh();
    },
    onError: (error) => toast.error(error.message),
  });
  const hasOthers = (sessions.data ?? []).some((session) => !session.current);

  return (
    <Panel
      title="Where you're signed in"
      description="Sign out any device you don't recognise, then change your password."
      actions={
        hasOthers &&
        !demo && (
          <Button variant="secondary" size="sm" loading={others.isPending} onClick={() => others.mutate()}>
            Sign out all others
          </Button>
        )
      }
    >
      {sessions.isPending && <RowsSkeleton rows={2} className="p-5" />}
      {sessions.isError && <ErrorState error={sessions.error} onRetry={() => sessions.refetch()} />}
      <ul className="divide-y divide-rule">
        {sessions.data?.map((session) => (
          <li key={session.id} className="flex items-center gap-3 px-5 py-3.5">
            <Laptop className="size-4 shrink-0 text-faint" aria-hidden="true" />
            <div className="min-w-0 flex-1">
              <p className="flex items-center gap-2 text-[0.8125rem] font-medium">
                {describeDevice(session.userAgent)}
                {session.current && <Badge tone="positive">This device</Badge>}
              </p>
              <p className="mt-0.5 truncate text-xs text-muted">
                {session.ipAddress ?? "Unknown address"} · signed in {formatRelative(session.startedAt)} ·
                active {formatRelative(session.lastActiveAt)}
              </p>
            </div>
            {!session.current && !demo && (
              <Button
                variant="ghost"
                size="sm"
                loading={revoke.isPending && revoke.variables === session.id}
                onClick={() => revoke.mutate(session.id)}
              >
                Sign out
              </Button>
            )}
          </li>
        ))}
      </ul>
    </Panel>
  );
}

function AppearancePanel({ theme }: { theme: Theme }) {
  return (
    <Panel>
      <div className="flex items-center justify-between gap-4 p-5">
        <div>
          <h2 className="text-sm font-semibold tracking-tight">Appearance</h2>
          <p className="text-xs text-muted">Match your device, or always use light or dark colours.</p>
        </div>
        <ThemeSwitcher initial={theme} />
      </div>
    </Panel>
  );
}

/** The signed-in person's own settings: profile, password, two-factor, devices and theme. */
export function SettingsView({ theme }: { theme: Theme }) {
  const me = useMe();
  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader title="Settings" description="Your profile and how you sign in." />
      {me.isPending && (
        <div className="space-y-6">
          <Skeleton className="h-56" />
          <Skeleton className="h-40" />
        </div>
      )}
      {me.isError && <ErrorState error={me.error} onRetry={() => me.refetch()} />}
      {me.data && (
        <div className="space-y-6">
          {me.data.demo && (
            <Notice title="This is a shared demo account">
              Everyone trying the demo signs in as {me.data.fullName.split(" ")[0]}, so the name, password and
              sign-in settings stay as they are. Open your own account to try these.
            </Notice>
          )}
          <ProfilePanel user={me.data} />
          <TwoFactorPanel user={me.data} />
          {!me.data.demo && <PasswordPanel />}
          <SessionsPanel demo={me.data.demo} />
          <AppearancePanel theme={theme} />
          <InstallAppPanel />
        </div>
      )}
    </div>
  );
}
