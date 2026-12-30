"use client";

import { format, parseISO } from "date-fns";
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from "recharts";
import type { BalancePoint } from "@/lib/api/types";
import { formatMoney } from "@/lib/format";

type Point = { date: string; value: number; label: string };

const compact = new Intl.NumberFormat("en-US", { notation: "compact", maximumFractionDigits: 1 });

/**
 * End-of-day balance over time. Numbers are converted to floats only to place points on the
 * chart; every amount the user reads is formatted from the exact decimal string.
 */
export function BalanceChart({ points }: { points: BalancePoint[] }) {
  const data: Point[] = points.map((point) => ({
    date: point.date,
    value: Number(point.balance.amount),
    label: formatMoney(point.balance),
  }));

  return (
    <div className="h-56 w-full" role="img" aria-label="Balance over time">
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
            dataKey="date"
            tickLine={false}
            axisLine={false}
            tick={{ fill: "var(--faint)", fontSize: 11 }}
            tickFormatter={(value: string) => format(parseISO(value), "d MMM")}
            minTickGap={40}
            tickMargin={8}
          />
          <YAxis
            tickLine={false}
            axisLine={false}
            width={44}
            tick={{ fill: "var(--faint)", fontSize: 11 }}
            tickFormatter={(value: number) => compact.format(value)}
          />
          <Tooltip
            cursor={{ stroke: "var(--rule-strong)" }}
            content={({ active, payload }) => {
              const point = payload?.[0]?.payload as Point | undefined;
              if (!active || !point) return null;
              return (
                <div className="rounded-md border border-rule bg-surface px-3 py-2 shadow-pop">
                  <p className="text-[0.6875rem] text-muted">
                    {format(parseISO(point.date), "EEE d MMM yyyy")}
                  </p>
                  <p className="figures text-[0.8125rem] font-semibold">{point.label}</p>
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
