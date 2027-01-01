"use client";

import { format, parseISO } from "date-fns";
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { BalancePoint } from "@/lib/api/types";
import { formatCompact, formatMoney } from "@/lib/format";

type Point = { date: string; value: number; label: string };

/**
 * End-of-day balance over time. Numbers are converted to floats only to place points on the
 * chart; every amount the user reads is formatted from the exact decimal string.
 */
export function BalanceChart({ points, compact = false }: { points: BalancePoint[]; compact?: boolean }) {
  const data: Point[] = points.map((point) => ({
    date: point.date,
    value: Number(point.balance.amount),
    label: formatMoney(point.balance),
  }));

  return (
    <div className={compact ? "h-32 w-full" : "h-56 w-full"} role="img" aria-label="Balance over time">
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={data} margin={{ top: 8, right: 4, bottom: 0, left: 0 }}>
          <defs>
            <linearGradient id="balanceFill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="var(--brand)" stopOpacity={0.14} />
              <stop offset="100%" stopColor="var(--brand)" stopOpacity={0} />
            </linearGradient>
          </defs>
          <CartesianGrid vertical={false} stroke="var(--rule)" strokeDasharray="0" />
          <XAxis
            hide={compact}
            dataKey="date"
            tickLine={false}
            axisLine={false}
            tick={{ fill: "var(--faint)", fontSize: 11 }}
            tickFormatter={(value: string) => format(parseISO(value), "d MMM")}
            minTickGap={40}
            tickMargin={8}
          />
          <YAxis
            hide={compact}
            // The small trend zooms in on the change; the full chart keeps zero in view.
            domain={compact ? ["auto", "auto"] : undefined}
            tickLine={false}
            axisLine={false}
            width={44}
            tick={{ fill: "var(--faint)", fontSize: 11 }}
            tickFormatter={formatCompact}
          />
          <Tooltip
            cursor={{ stroke: "var(--rule-strong)" }}
            content={({ active, payload }) => {
              const point = payload?.[0]?.payload as Point | undefined;
              if (!active || !point) return null;
              return (
                <div className="rounded-md border border-rule bg-surface px-3 py-2 shadow-pop">
                  <p className="text-xs text-muted">{format(parseISO(point.date), "EEE d MMM yyyy")}</p>
                  <p className="figures text-sm font-semibold">{point.label}</p>
                </div>
              );
            }}
          />
          <Area
            type="monotone"
            dataKey="value"
            stroke="var(--brand)"
            strokeWidth={1.75}
            fill="url(#balanceFill)"
            isAnimationActive={false}
            activeDot={{ r: 3.5, strokeWidth: 0, fill: "var(--brand)" }}
          />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  );
}
