"use client";

import { useState, type FormEvent } from "react";
import { FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Field } from "@/components/ui/field";
import { Input, Select } from "@/components/ui/input";
import { ApiError, NETWORK_ERROR } from "@/lib/api/errors";
import { postJson } from "./sign-in-flow";

// The currencies the bank supports. The API checks the choice again.
const CURRENCIES = [
  { code: "EUR", name: "Euro" },
  { code: "USD", name: "US dollar" },
  { code: "GBP", name: "British pound" },
  { code: "CHF", name: "Swiss franc" },
];

const MIN_PASSWORD = 10;

/** Sign-up form. Field errors from the API (e.g. email already taken) show under the right field. */
export function RegisterForm({ next }: { next?: string }) {
  const [form, setForm] = useState({ fullName: "", email: "", password: "", currency: "EUR" });
  const [error, setError] = useState<ApiError | null>(null);
  const [touched, setTouched] = useState(false);
  const [pending, setPending] = useState(false);

  const update = (field: keyof typeof form) => (event: { target: { value: string } }) =>
    setForm((current) => ({ ...current, [field]: event.target.value }));

  const passwordTooShort = form.password.length > 0 && form.password.length < MIN_PASSWORD;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setTouched(true);
    if (!form.fullName.trim() || !form.email.trim() || form.password.length < MIN_PASSWORD) return;
    setPending(true);
    setError(null);
    try {
      const result = await postJson("/api/session/register", {
        ...form,
        fullName: form.fullName.trim(),
        email: form.email.trim(),
      });
      if (result.step === "AUTHENTICATED") window.location.assign(next ?? result.home);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught : NETWORK_ERROR);
      setPending(false);
    }
  }

  const emailTaken = error?.code === "EMAIL_TAKEN" ? error.message : undefined;

  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      <Field
        label="Full name"
        error={
          error?.fieldMessage("fullName") ??
          (touched && !form.fullName.trim() ? "Enter your name" : undefined)
        }
      >
        <Input
          name="name"
          autoComplete="name"
          value={form.fullName}
          onChange={update("fullName")}
          autoFocus
        />
      </Field>
      <Field
        label="Email"
        error={
          emailTaken ??
          error?.fieldMessage("email") ??
          (touched && !form.email.trim() ? "Enter your email address" : undefined)
        }
      >
        <Input type="email" name="email" autoComplete="email" value={form.email} onChange={update("email")} />
      </Field>
      <Field
        label="Password"
        hint={`At least ${MIN_PASSWORD} characters.`}
        error={
          error?.fieldMessage("password") ??
          ((touched || passwordTooShort) && form.password.length < MIN_PASSWORD
            ? `Use at least ${MIN_PASSWORD} characters`
            : undefined)
        }
      >
        <Input
          type="password"
          name="new-password"
          autoComplete="new-password"
          value={form.password}
          onChange={update("password")}
        />
      </Field>
      <Field label="Account currency" hint="You can open accounts in other currencies later.">
        <Select name="currency" value={form.currency} onChange={update("currency")}>
          {CURRENCIES.map((currency) => (
            <option key={currency.code} value={currency.code}>
              {currency.code} · {currency.name}
            </option>
          ))}
        </Select>
      </Field>
      {error && !emailTaken && error.fieldErrors.length === 0 && <FormError error={error} />}
      <Button type="submit" size="lg" className="w-full" loading={pending}>
        Create account
      </Button>
      <p className="text-center text-xs text-muted">
        This is a demo bank. Your first account comes with play money to try things out; no real money is
        involved.
      </p>
    </form>
  );
}
