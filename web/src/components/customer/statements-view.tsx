"use client";

import { Download, FileSpreadsheet, FileText } from "lucide-react";
import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import { PageHeader, Panel } from "@/components/layout-parts";
import { EmptyState, ErrorState, FormError } from "@/components/states";
import { Button } from "@/components/ui/button";
import { Field } from "@/components/ui/field";
import { Input, Select } from "@/components/ui/input";
import { Segmented } from "@/components/ui/segmented";
import { Skeleton } from "@/components/ui/skeleton";
import { ApiError, NETWORK_ERROR, toApiError } from "@/lib/api/errors";
import { presetRange, todayIso, type PeriodPreset } from "@/lib/dates";
import { formatDate } from "@/lib/format";
import { useAccounts } from "@/lib/queries";

type Format = "PDF" | "CSV";

const PRESETS: { value: PeriodPreset; label: string }[] = [
  { value: "this-month", label: "This month" },
  { value: "last-month", label: "Last month" },
  { value: "last-90", label: "Last 90 days" },
  { value: "this-year", label: "This year" },
  { value: "custom", label: "Custom dates" },
];

/** Reads the file name from a Content-Disposition header, if the API sent one. */
function fileNameFrom(header: string | null, fallback: string) {
  const match = header?.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i);
  return match?.[1] ? decodeURIComponent(match[1]) : fallback;
}

/** Download an account statement as PDF or CSV for any period up to a year. */
export function StatementsView({ initialAccount }: { initialAccount?: string }) {
  const accounts = useAccounts();
  const [accountChoice, setAccountChoice] = useState(initialAccount ?? "");
  const [preset, setPreset] = useState<PeriodPreset>("last-month");
  const [custom, setCustom] = useState(() => presetRange("this-month"));
  const [format, setFormat] = useState<Format>("PDF");
  const [error, setError] = useState<ApiError | null>(null);
  const [downloading, setDownloading] = useState(false);

  const list = accounts.data ?? [];
  const account = list.find((item) => item.id === accountChoice) ?? list[0];
  const range = preset === "custom" ? custom : presetRange(preset);
  const rangeInvalid = !range.from || !range.to || range.from > range.to;

  async function download(event: FormEvent) {
    event.preventDefault();
    if (!account || rangeInvalid) return;
    setDownloading(true);
    setError(null);
    try {
      const query = new URLSearchParams({ from: range.from, to: range.to, format });
      const response = await fetch(`/api/v1/accounts/${account.id}/statement?${query}`);
      if (!response.ok) {
        throw toApiError(response.status, await response.json().catch(() => null));
      }
      const blob = await response.blob();
      const name = fileNameFrom(
        response.headers.get("content-disposition"),
        `statement-${range.from}-${range.to}.${format.toLowerCase()}`,
      );
      // Hand the file to the browser as a normal download.
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = name;
      document.body.append(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 10_000);
      toast.success("Statement downloaded", { description: name });
    } catch (caught) {
      setError(caught instanceof ApiError ? caught : NETWORK_ERROR);
    } finally {
      setDownloading(false);
    }
  }

  return (
    <>
      <PageHeader
        title="Statements"
        description="Official record of every entry on an account, for any period up to a year."
      />
      <div className="max-w-xl">
        {accounts.isPending ? (
          <Skeleton className="h-80 rounded-lg" />
        ) : accounts.isError ? (
          <Panel>
            <ErrorState error={accounts.error} onRetry={() => accounts.refetch()} />
          </Panel>
        ) : !account ? (
          <Panel>
            <EmptyState
              title="No accounts yet"
              description="Statements become available once you have an account."
            />
          </Panel>
        ) : (
          <Panel bodyClassName="p-5 sm:p-6">
            <form onSubmit={download} className="space-y-5">
              <Field label="Account">
                <Select value={account.id} onChange={(event) => setAccountChoice(event.target.value)}>
                  {list.map((item) => (
                    <option key={item.id} value={item.id}>
                      {item.name} · {item.currency}
                      {item.status === "CLOSED" ? " (closed)" : ""}
                    </option>
                  ))}
                </Select>
              </Field>

              <Field label="Period">
                <Select value={preset} onChange={(event) => setPreset(event.target.value as PeriodPreset)}>
                  {PRESETS.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </Select>
              </Field>

              {preset === "custom" ? (
                <div className="grid grid-cols-2 gap-4">
                  <Field label="From">
                    <Input
                      type="date"
                      value={custom.from}
                      max={todayIso()}
                      onChange={(event) => setCustom((value) => ({ ...value, from: event.target.value }))}
                    />
                  </Field>
                  <Field label="To" error={rangeInvalid ? "Must be on or after the start date" : undefined}>
                    <Input
                      type="date"
                      value={custom.to}
                      max={todayIso()}
                      onChange={(event) => setCustom((value) => ({ ...value, to: event.target.value }))}
                    />
                  </Field>
                </div>
              ) : (
                <p className="-mt-3 text-xs text-muted">
                  {formatDate(range.from)} – {formatDate(range.to)}
                </p>
              )}

              <div className="flex flex-col gap-1.5">
                <span className="text-[0.8125rem] font-medium">Format</span>
                <Segmented
                  label="Format"
                  value={format}
                  onChange={setFormat}
                  options={[
                    { value: "PDF", label: "PDF" },
                    { value: "CSV", label: "CSV" },
                  ]}
                  className="w-fit"
                />
                <p className="flex items-center gap-1.5 text-xs text-muted">
                  {format === "PDF" ? (
                    <FileText className="size-3.5" />
                  ) : (
                    <FileSpreadsheet className="size-3.5" />
                  )}
                  {format === "PDF"
                    ? "A printable document with opening and closing balances."
                    : "Every entry as a row, ready for a spreadsheet."}
                </p>
              </div>

              <FormError error={error} />

              <div className="flex justify-end border-t border-rule pt-5">
                <Button type="submit" size="lg" loading={downloading} disabled={rangeInvalid}>
                  <Download />
                  Download {format}
                </Button>
              </div>
            </form>
          </Panel>
        )}
      </div>
    </>
  );
}
