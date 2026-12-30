import type { ReactNode } from "react";

/** The heading block at the top of a website page. */
export function PageIntro({
  eyebrow,
  title,
  children,
}: {
  eyebrow: string;
  title: string;
  children?: ReactNode;
}) {
  return (
    <div className="max-w-2xl">
      <p className="text-xs font-medium tracking-[0.14em] text-brand uppercase">{eyebrow}</p>
      <h1 className="mt-3 text-3xl font-semibold tracking-tight sm:text-4xl">{title}</h1>
      {children && <div className="mt-4 text-base leading-relaxed text-ink-soft">{children}</div>}
    </div>
  );
}

/** Long-form text, such as the legal pages. */
export function Prose({ children }: { children: ReactNode }) {
  return (
    <div className="max-w-2xl space-y-4 text-[0.9375rem] leading-relaxed text-ink-soft [&_a]:font-medium [&_a]:text-brand [&_a:hover]:underline [&_h2]:pt-6 [&_h2]:text-lg [&_h2]:font-semibold [&_h2]:tracking-tight [&_h2]:text-ink [&_li]:pl-1 [&_strong]:font-medium [&_strong]:text-ink [&_ul]:list-disc [&_ul]:space-y-1.5 [&_ul]:pl-5">
      {children}
    </div>
  );
}
