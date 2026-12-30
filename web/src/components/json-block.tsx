/** Pretty-prints a JSON string (or shows it as-is if it isn't valid JSON). */
export function JsonBlock({ value }: { value: string | null | undefined }) {
  let text = value ?? "";
  try {
    text = JSON.stringify(JSON.parse(text), null, 2);
  } catch {
    // Not JSON: show the raw text.
  }
  return (
    <pre className="max-h-80 overflow-auto rounded-md border border-rule bg-sunken p-3 font-mono text-xs leading-relaxed text-ink-soft">
      {text || "—"}
    </pre>
  );
}
