import Image, { type StaticImageData } from "next/image";
import { cn } from "@/lib/utils";

/** A screenshot taken once in light mode and once in dark mode. */
export type Shot = { light: StaticImageData; dark: StaticImageData };

/**
 * A screenshot of the app in the visitor's colour theme. With `address` it sits in a simple
 * browser window, so it reads as a working product rather than a picture.
 */
export function ProductShot({
  shot,
  alt,
  sizes,
  address,
  eager = false,
  className,
}: {
  shot: Shot;
  alt: string;
  sizes: string;
  address?: string;
  /** Load straight away instead of when scrolled near, for a screenshot at the top of the page. */
  eager?: boolean;
  className?: string;
}) {
  const image = { sizes, loading: eager ? "eager" : "lazy", placeholder: "blur" } as const;
  return (
    <figure className={cn("overflow-hidden rounded-xl border border-rule bg-surface shadow-pop", className)}>
      {address && (
        <div className="flex h-9 items-center border-b border-rule bg-sunken px-4" aria-hidden="true">
          <span className="flex gap-1.5">
            <span className="size-2.5 rounded-full bg-rule-strong" />
            <span className="size-2.5 rounded-full bg-rule-strong" />
            <span className="size-2.5 rounded-full bg-rule-strong" />
          </span>
          <span className="mx-auto rounded-md bg-surface px-3 py-0.5 text-xs text-muted">{address}</span>
        </div>
      )}
      <Image src={shot.light} alt={alt} {...image} className="w-full dark:hidden" />
      <Image src={shot.dark} alt={alt} {...image} className="hidden w-full dark:block" />
    </figure>
  );
}
