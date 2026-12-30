"use client";

import { useQueryClient } from "@tanstack/react-query";
import { useCallback, useEffect, useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogFooter } from "@/components/ui/dialog";

const IDLE_LIMIT_MS = 15 * 60_000;
const WARNING_MS = 60_000;
const ACTIVITY_EVENTS = ["pointerdown", "keydown", "wheel", "touchstart"] as const;

/**
 * Signs staff out after 15 minutes without activity, with a one-minute warning first. The console
 * keeps polling the review queue in the background, so the session must not depend on requests
 * alone: only a real person using the page counts as activity.
 */
export function IdleSignOut() {
  const queryClient = useQueryClient();
  // Set when the console opens; zero until then.
  const lastActivity = useRef(0);
  const [secondsLeft, setSecondsLeft] = useState<number | null>(null);

  const signOut = useCallback(async () => {
    await fetch("/api/session/logout", { method: "POST" }).catch(() => undefined);
    queryClient.clear();
    // A full page load (not client navigation), so no cached console data survives the sign-out.
    window.location.assign(new URL("/staff/sign-in?idle=1", window.location.origin).href);
  }, [queryClient]);

  useEffect(() => {
    if (lastActivity.current === 0) lastActivity.current = Date.now();
    const markActive = () => {
      // While the warning is showing, only the "stay signed in" button counts.
      if (secondsLeft === null) lastActivity.current = Date.now();
    };
    for (const name of ACTIVITY_EVENTS) window.addEventListener(name, markActive, { passive: true });

    const timer = window.setInterval(() => {
      const idleFor = Date.now() - lastActivity.current;
      if (idleFor >= IDLE_LIMIT_MS) {
        window.clearInterval(timer);
        void signOut();
      } else if (idleFor >= IDLE_LIMIT_MS - WARNING_MS) {
        setSecondsLeft(Math.ceil((IDLE_LIMIT_MS - idleFor) / 1000));
      }
    }, 1000);

    return () => {
      window.clearInterval(timer);
      for (const name of ACTIVITY_EVENTS) window.removeEventListener(name, markActive);
    };
  }, [secondsLeft, signOut]);

  function stay() {
    lastActivity.current = Date.now();
    setSecondsLeft(null);
  }

  return (
    <Dialog open={secondsLeft !== null} onOpenChange={(open) => !open && stay()}>
      <DialogContent
        size="sm"
        title="Are you still there?"
        description={`For security, you'll be signed out in ${secondsLeft ?? 0} seconds.`}
      >
        <p className="text-[0.8125rem] text-ink-soft">
          Staff sessions end after 15 minutes without activity, so an unattended screen can&apos;t be used by
          someone else.
        </p>
        <DialogFooter>
          <Button variant="secondary" onClick={() => void signOut()}>
            Sign out now
          </Button>
          <Button onClick={stay}>Stay signed in</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
