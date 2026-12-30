"use client";

import { Check, Smartphone } from "lucide-react";
import { useEffect, useState, useSyncExternalStore } from "react";
import { Panel } from "@/components/layout-parts";
import { Button } from "@/components/ui/button";

/** Chromium's install event. Not in TypeScript's DOM types because other browsers don't have it. */
type InstallPromptEvent = Event & {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed" }>;
};

type Platform = "installed" | "ios" | "other" | "unknown";

const noSubscription = () => () => {};

function detectPlatform(): Platform {
  if (window.matchMedia("(display-mode: standalone)").matches) return "installed";
  // iPadOS reports itself as a Mac, but only the iPad version has a touch screen.
  const ios =
    /iPhone|iPad|iPod/.test(navigator.userAgent) ||
    (navigator.userAgent.includes("Mac") && navigator.maxTouchPoints > 1);
  return ios ? "ios" : "other";
}

/** Offers to install CoreLedger on the home screen, or explains how on browsers without a button. */
export function InstallAppPanel() {
  const platform = useSyncExternalStore(noSubscription, detectPlatform, (): Platform => "unknown");
  const [prompt, setPrompt] = useState<InstallPromptEvent | null>(null);
  const [installed, setInstalled] = useState(false);

  useEffect(() => {
    const onPrompt = (event: Event) => {
      // Keep the browser's own mini-bar away and show our button instead.
      event.preventDefault();
      setPrompt(event as InstallPromptEvent);
    };
    const onInstalled = () => setInstalled(true);
    window.addEventListener("beforeinstallprompt", onPrompt);
    window.addEventListener("appinstalled", onInstalled);
    return () => {
      window.removeEventListener("beforeinstallprompt", onPrompt);
      window.removeEventListener("appinstalled", onInstalled);
    };
  }, []);

  if (platform === "unknown") return null;

  async function install() {
    if (!prompt) return;
    await prompt.prompt();
    const choice = await prompt.userChoice;
    if (choice.outcome === "accepted") setInstalled(true);
    setPrompt(null);
  }

  let body;
  if (installed || platform === "installed") {
    body = (
      <p className="inline-flex items-center gap-1.5 text-[0.8125rem] text-credit">
        <Check className="size-4" aria-hidden="true" />
        Installed on this device
      </p>
    );
  } else if (prompt) {
    body = (
      <Button variant="secondary" onClick={install}>
        <Smartphone />
        Install app
      </Button>
    );
  } else if (platform === "ios") {
    body = (
      <p className="max-w-xs text-[0.8125rem] text-muted">
        In Safari, tap the Share button, then <span className="font-medium text-ink">Add to Home Screen</span>
        .
      </p>
    );
  } else {
    body = (
      <p className="max-w-xs text-[0.8125rem] text-muted">
        Open your browser&apos;s menu and choose <span className="font-medium text-ink">Install</span> or{" "}
        <span className="font-medium text-ink">Add to Home screen</span>.
      </p>
    );
  }

  return (
    <Panel>
      <div className="flex flex-col gap-3 p-5 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h2 className="text-sm font-semibold tracking-tight">App</h2>
          <p className="text-xs text-muted">
            Put CoreLedger on your home screen and open it like any other app.
          </p>
        </div>
        {body}
      </div>
    </Panel>
  );
}
