import type { ComponentProps } from "react";
import { cn } from "@/lib/utils";

/** Plain, dense tables with hairline rules, scrolling sideways on small screens. */
export function Table({ className, ...props }: ComponentProps<"table">) {
  return (
    <div className="-mx-px overflow-x-auto">
      <table className={cn("w-full border-collapse text-left text-[0.8125rem]", className)} {...props} />
    </div>
  );
}

export function THead({ className, ...props }: ComponentProps<"thead">) {
  return <thead className={cn("border-b border-rule", className)} {...props} />;
}

export function TBody({ className, ...props }: ComponentProps<"tbody">) {
  return <tbody className={cn("divide-y divide-rule", className)} {...props} />;
}

export function TR({ className, ...props }: ComponentProps<"tr">) {
  return <tr className={cn("transition-colors", className)} {...props} />;
}

export function TH({ className, ...props }: ComponentProps<"th">) {
  return (
    <th
      className={cn(
        "h-9 px-4 text-[0.6875rem] font-medium tracking-wide whitespace-nowrap text-muted uppercase first:pl-5 last:pr-5",
        className,
      )}
      {...props}
    />
  );
}

export function TD({ className, ...props }: ComponentProps<"td">) {
  return <td className={cn("h-12 px-4 align-middle first:pl-5 last:pr-5", className)} {...props} />;
}
