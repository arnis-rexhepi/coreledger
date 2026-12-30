"use client";

import { ArrowLeft, Copy, ShieldCheck } from "lucide-react";
import { useState, type FormEvent } from "react";
import { FormError, Notice } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Field } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { ApiError, NETWORK_ERROR, toApiError } from "@/lib/api/errors";
import { CodeInput } from "./code-input";
import { QrCode } from "./qr-code";

type Portal = "customer" | "staff";

type StepResult =
  | { step: "AUTHENTICATED"; home: string }
  | {
      step: "TWO_FACTOR_REQUIRED" | "TWO_FACTOR_SETUP_REQUIRED";
      expiresAt: string;
      secret?: string | null;
      otpauthUri?: string | null;
    };

type Stage = { kind: "password" } | { kind: "code" } | { kind: "setup"; secret: string; otpauthUri: string };

/** Posts to one of the app's session routes and returns its next step, or throws an ApiError. */
export async function postJson(url: string, body: unknown): Promise<StepResult> {
  let response: Response;
  try {
    response = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
  } catch {
    throw NETWORK_ERROR;
  }
  const payload = await response.json().catch(() => null);
  if (!response.ok) throw toApiError(response.status, payload);
  return payload as StepResult;
}

// Groups of four are easier to type into an authenticator app by hand.
function groupSecret(secret: string) {
  return secret.match(/.{1,4}/g)?.join(" ") ?? secret;
}

/**
 * Sign-in for customers and staff: email and password, then (when needed) the 6-digit code from
 * an authenticator app. A staff member without an app sets one up here on their first sign-in.
 */
export function SignInFlow({
  portal,
  next,
  expired,
  idle,
}: {
  portal: Portal;
  next?: string;
  expired?: boolean;
  idle?: boolean;
}) {
  const [stage, setStage] = useState<Stage>({ kind: "password" });
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [code, setCode] = useState("");
  const [error, setError] = useState<ApiError | null>(null);
  const [pending, setPending] = useState(false);
  const [copied, setCopied] = useState(false);

  function finish(result: StepResult) {
    if (result.step === "AUTHENTICATED") {
      // A full page load, so the new session cookies are used by every server component.
      window.location.assign(next ?? result.home);
      return;
    }
    setPending(false);
    setCode("");
    if (result.step === "TWO_FACTOR_SETUP_REQUIRED" && result.secret && result.otpauthUri) {
      setStage({ kind: "setup", secret: result.secret, otpauthUri: result.otpauthUri });
    } else {
      setStage({ kind: "code" });
    }
  }

  async function run(action: () => Promise<StepResult>) {
    setPending(true);
    setError(null);
    try {
      finish(await action());
    } catch (caught) {
      const apiError = caught instanceof ApiError ? caught : NETWORK_ERROR;
      setPending(false);
      if (apiError.code === "TWO_FACTOR_CHALLENGE_EXPIRED") {
        setStage({ kind: "password" });
        setPassword("");
      }
      if (apiError.code === "INVALID_TWO_FACTOR_CODE") setCode("");
      setError(apiError);
    }
  }

  function submitPassword(event: FormEvent) {
    event.preventDefault();
    const url = portal === "staff" ? "/api/session/staff-login" : "/api/session/login";
    void run(() => postJson(url, { email: email.trim(), password }));
  }

  function submitCode(event: FormEvent) {
    event.preventDefault();
    void run(() => postJson("/api/session/two-factor", { code }));
  }

  function startOver() {
    setStage({ kind: "password" });
    setError(null);
    setCode("");
    setPassword("");
  }

  async function copySecret(secret: string) {
    await navigator.clipboard?.writeText(secret).catch(() => undefined);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 2000);
  }

  if (stage.kind === "password") {
    return (
      <div className="space-y-6">
        {idle && !error && (
          <Notice title="Signed out after 15 minutes without activity">
            Staff sessions end automatically when nobody is using them. Please sign in again.
          </Notice>
        )}
        {expired && !idle && !error && (
          <Notice title="Your session ended">
            For your security you were signed out. Please sign in again.
          </Notice>
        )}
        <form onSubmit={submitPassword} className="space-y-4" noValidate>
          <Field label={portal === "staff" ? "Work email" : "Email"}>
            <Input
              type="email"
              name="email"
              autoComplete="username"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              required
              autoFocus
            />
          </Field>
          <Field label="Password">
            <Input
              type="password"
              name="password"
              autoComplete="current-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              required
            />
          </Field>
          <FormError error={error} />
          <Button
            type="submit"
            size="lg"
            className="w-full"
            loading={pending}
            disabled={pending || !email || !password}
          >
            {portal === "staff" ? "Continue" : "Sign in"}
          </Button>
        </form>
      </div>
    );
  }

  const codeForm = (
    <form onSubmit={submitCode} className="space-y-4" noValidate>
      <Field label="6-digit code">
        <CodeInput value={code} onChange={setCode} autoFocus required />
      </Field>
      <FormError error={error} />
      <Button
        type="submit"
        size="lg"
        className="w-full"
        loading={pending}
        disabled={pending || code.length !== 6}
      >
        {stage.kind === "setup" ? "Confirm and sign in" : "Verify and sign in"}
      </Button>
      <button
        type="button"
        onClick={startOver}
        className="flex w-full cursor-pointer items-center justify-center gap-1.5 text-xs font-medium text-muted hover:text-ink"
      >
        <ArrowLeft className="size-3.5" aria-hidden="true" />
        Use a different account
      </button>
    </form>
  );

  if (stage.kind === "code") {
    return (
      <div className="space-y-6">
        <div className="flex gap-3 rounded-md border border-rule bg-sunken/60 px-3.5 py-3 text-[0.8125rem] text-ink-soft">
          <ShieldCheck className="mt-0.5 size-4 shrink-0 text-brand" aria-hidden="true" />
          <p>Open your authenticator app and enter the code shown for CoreLedger.</p>
        </div>
        {codeForm}
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="text-[0.8125rem] font-medium text-ink">Set up two-factor sign-in</p>
        <p className="mt-1 text-[0.8125rem] text-muted">
          Staff accounts need a second step. Scan the code with an authenticator app (Google Authenticator,
          1Password, Microsoft Authenticator), then enter the 6 digits it shows.
        </p>
      </div>
      <div className="flex items-start gap-4">
        <QrCode
          value={stage.otpauthUri}
          label="QR code for your authenticator app"
          className="size-36 shrink-0 rounded-md border border-rule"
        />
        <div className="min-w-0 space-y-1.5 text-xs text-muted">
          <p>Can&apos;t scan? Enter this key instead:</p>
          <p className="font-mono text-[0.8125rem] leading-relaxed break-all text-ink">
            {groupSecret(stage.secret)}
          </p>
          <button
            type="button"
            onClick={() => copySecret(stage.secret)}
            className="inline-flex cursor-pointer items-center gap-1 font-medium text-brand hover:underline"
          >
            <Copy className="size-3.5" aria-hidden="true" />
            {copied ? "Copied" : "Copy key"}
          </button>
        </div>
      </div>
      {codeForm}
    </div>
  );
}
