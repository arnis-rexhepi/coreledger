"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { Button } from "./ui/button";
import { formatCount } from "@/lib/format";

/** Previous/next paging under a table. Pages are zero-based, like the API. */
export function Pagination({
  page,
  totalPages,
  totalItems,
  onPageChange,
  busy = false,
}: {
  page: number;
  totalPages: number;
  totalItems: number;
  onPageChange: (page: number) => void;
  busy?: boolean;
}) {
  if (totalPages <= 1) return null;
  return (
    <nav
      className="flex items-center justify-between gap-4 border-t border-rule px-5 py-3 text-xs text-muted"
      aria-label="Pagination"
    >
      <span className="figures">
        Page {page + 1} of {totalPages} · {formatCount(totalItems)} items
      </span>
      <div className="flex gap-1.5">
        <Button
          variant="secondary"
          size="sm"
          onClick={() => onPageChange(page - 1)}
          disabled={page === 0 || busy}
          aria-label="Previous page"
        >
          <ChevronLeft />
          Previous
        </Button>
        <Button
          variant="secondary"
          size="sm"
          onClick={() => onPageChange(page + 1)}
          disabled={page + 1 >= totalPages || busy}
          aria-label="Next page"
        >
          Next
          <ChevronRight />
        </Button>
      </div>
    </nav>
  );
}
