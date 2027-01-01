import type { ReactNode } from "react";
import { cn } from "@/lib/utils";

/** The heading block at the top of a website page. */
export function PageIntro({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="max-w-3xl">
      <h1 className="text-4xl leading-[1.05] font-semibold tracking-[-0.03em] text-balance sm:text-5xl">
        {title}
      </h1>
      {children && <div className="mt-5 text-lg leading-relaxed text-ink-soft">{children}</div>}
    </div>
  );
}

/** A section heading on a website page, with an optional line of lead text. */
export function SectionHeading({
  title,
  children,
  className,
}: {
  title: string;
  children?: ReactNode;
  className?: string;
}) {
  return (
    <div className={cn("max-w-2xl", className)}>
      <h2 className="text-3xl leading-tight font-semibold tracking-[-0.025em] text-balance sm:text-4xl">
        {title}
      </h2>
      {children && <p className="mt-4 text-lg leading-relaxed text-ink-soft">{children}</p>}
    </div>
  );
}

/** Long-form text, such as the legal pages. */
export function Prose({ children }: { children: ReactNode }) {
  return (
    <div className="space-y-4 leading-relaxed text-ink-soft [&_a]:font-medium [&_a]:text-brand [&_a:hover]:underline [&_h2]:pt-6 [&_h2]:text-xl [&_h2]:font-semibold [&_h2]:tracking-tight [&_h2]:text-ink [&_li]:pl-1 [&_strong]:font-medium [&_strong]:text-ink [&_ul]:list-disc [&_ul]:space-y-2 [&_ul]:pl-5">
      {children}
    </div>
  );
}
