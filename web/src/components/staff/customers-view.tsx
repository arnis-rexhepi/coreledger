"use client";

import { Search, Users } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { PageHeader, Panel } from "@/components/layout-parts";
import { Pagination } from "@/components/pagination";
import { DemoPrivacyNote } from "@/components/staff/demo-privacy-note";
import { EmptyState, ErrorState, RowsSkeleton } from "@/components/states";
import { Input } from "@/components/ui/input";
import { Table, TBody, TD, TH, THead, TR } from "@/components/ui/table";
import { formatDate } from "@/lib/format";
import { useAdminCustomers } from "@/lib/queries";
import { useDebounced } from "@/lib/use-debounced";
import { cn } from "@/lib/utils";

/** Find a customer by name or email. */
export function CustomersView() {
  const [query, setQuery] = useState("");
  const [page, setPage] = useState(0);
  const search = useDebounced(query.trim(), 300);
  const customers = useAdminCustomers(search, page);

  return (
    <>
      <PageHeader title="Customers" description="Look up a customer to see their accounts and act on them." />
      <DemoPrivacyNote>
        People who opened their own account are shown with a first name, an initial and a masked email, and
        search only finds the demo customers. Staff in a real bank see full details.
      </DemoPrivacyNote>
      <Panel>
        <div className="border-b border-rule p-3">
          <div className="relative max-w-sm">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-faint" />
            <Input
              type="search"
              value={query}
              onChange={(event) => {
                setQuery(event.target.value);
                setPage(0);
              }}
              placeholder="Search by name or email"
              className="pl-9"
              aria-label="Search customers"
            />
          </div>
        </div>
        {customers.isPending ? (
          <RowsSkeleton rows={8} />
        ) : customers.isError ? (
          <ErrorState error={customers.error} onRetry={() => customers.refetch()} />
        ) : customers.data.items.length === 0 ? (
          <EmptyState
            icon={<Users />}
            title={search ? "No customers match" : "No customers yet"}
            description={
              search ? `Nothing found for “${search}”.` : "Customers appear here once they sign up."
            }
          />
        ) : (
          <>
            <Table>
              <THead>
                <TR>
                  <TH>Name</TH>
                  <TH className="hidden sm:table-cell">Email</TH>
                  <TH className="text-right">Joined</TH>
                </TR>
              </THead>
              <TBody className={cn(customers.isPlaceholderData && "opacity-60")}>
                {customers.data.items.map((customer) => (
                  <TR key={customer.id} className="hover:bg-sunken/60">
                    <TD>
                      <Link href={`/staff/customers/${customer.id}`} className="font-medium hover:text-brand">
                        {customer.fullName}
                      </Link>
                      <span className="block text-xs text-muted sm:hidden">{customer.email}</span>
                    </TD>
                    <TD className="hidden text-muted sm:table-cell">{customer.email}</TD>
                    <TD className="text-right whitespace-nowrap text-muted">
                      {formatDate(customer.createdAt)}
                    </TD>
                  </TR>
                ))}
              </TBody>
            </Table>
            <Pagination
              page={customers.data.page}
              totalPages={customers.data.totalPages}
              totalItems={customers.data.totalItems}
              onPageChange={setPage}
              busy={customers.isFetching}
            />
          </>
        )}
      </Panel>
    </>
  );
}
