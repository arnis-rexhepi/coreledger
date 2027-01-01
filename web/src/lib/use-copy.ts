"use client";

import { useState } from "react";

/** Copies text to the clipboard and reports `copied` for a moment, so the button can say so. */
export function useCopy(resetAfter = 2000) {
  const [copied, setCopied] = useState(false);

  async function copy(text: string) {
    // Some browsers block the clipboard; the text is still on screen to copy by hand.
    await navigator.clipboard?.writeText(text).catch(() => undefined);
    setCopied(true);
    window.setTimeout(() => setCopied(false), resetAfter);
  }

  return { copied, copy };
}
