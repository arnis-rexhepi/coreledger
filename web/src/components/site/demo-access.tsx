"use client";

import { ArrowRight } from "lucide-react";
import { useState } from "react";
import { FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { ApiError, NETWORK_ERROR } from "@/lib/api/errors";
import { postJson } from "@/components/auth/sign-in-flow";

type Who = "customer" | "staff";

/** The "enter the demo" button for one of the demo people. */
export function DemoAccessButton({ who, label }: { who: Who; label: string }) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  async function enter() {
    setPending(true);
    setError(null);
    try {
      const result = await postJson("/api/session/demo", { as: who });
      if (result.step === "AUTHENTICATED") window.location.assign(result.home);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught : NETWORK_ERROR);
      setPending(false);
    }
  }

  return (
    <div className="space-y-3">
      <Button size="lg" className="w-full" loading={pending} onClick={enter}>
        {label}
        <ArrowRight />
      </Button>
      <FormError error={error} />
    </div>
  );
}
