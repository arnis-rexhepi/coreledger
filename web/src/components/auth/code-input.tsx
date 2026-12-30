"use client";

import type { ComponentProps } from "react";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";

/**
 * A field for a 6-digit sign-in code. Keeps digits only, shows a numeric keypad on phones and lets
 * the phone's keyboard suggest codes it received.
 */
export function CodeInput({
  value,
  onChange,
  className,
  ...props
}: Omit<ComponentProps<"input">, "onChange" | "value"> & {
  value: string;
  onChange: (code: string) => void;
}) {
  return (
    <Input
      inputMode="numeric"
      autoComplete="one-time-code"
      pattern="[0-9]*"
      maxLength={7}
      placeholder="000 000"
      value={value.length > 3 ? `${value.slice(0, 3)} ${value.slice(3)}` : value}
      onChange={(event) => onChange(event.target.value.replace(/\D/g, "").slice(0, 6))}
      className={cn("figures h-11 text-center font-mono text-lg tracking-[0.3em]", className)}
      {...props}
    />
  );
}
