import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { formatINRCompact } from '../../../lib/format'
import { usePrefersReducedMotion } from '../../../lib/usePrefersReducedMotion'
import { CHART, ChartTooltip } from '../../dashboard/components/chartTheme'
import type { SpendingTrend } from '../../../lib/analytics'

interface SpendingTrendChartProps {
  trend: SpendingTrend
}

/** Adaptive daily/monthly debit spending trend area chart. */
export function SpendingTrendChart({ trend }: SpendingTrendChartProps) {
  const reduced = usePrefersReducedMotion()

  if (trend.points.length === 0) {
    return (
      <div className="flex h-72 items-center justify-center rounded-xl border border-border bg-surface-2/40 px-4 text-center text-sm text-faint">
        No expense trend data in this period
      </div>
    )
  }

  return (
    <div className="h-72 w-full">
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={trend.points} margin={{ top: 8, right: 8, left: 4, bottom: 0 }}>
          <defs>
            <linearGradient id="analyticsSpendGrad" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor={CHART.expense} stopOpacity={0.28} />
              <stop offset="100%" stopColor={CHART.expense} stopOpacity={0.0} />
            </linearGradient>
          </defs>
          <CartesianGrid vertical={false} stroke={CHART.grid} strokeDasharray="3 3" />
          <XAxis
            dataKey="label"
            axisLine={false}
            tickLine={false}
            tick={{ fill: CHART.axis, fontSize: 11 }}
            dy={8}
            minTickGap={20}
          />
          <YAxis
            axisLine={false}
            tickLine={false}
            width={52}
            tick={{ fill: CHART.axis, fontSize: 11 }}
            tickFormatter={(v: number) => formatINRCompact(v)}
          />
          <Tooltip
            cursor={{ stroke: CHART.grid, strokeWidth: 1 }}
            content={<ChartTooltip />}
          />
          <Area
            type="monotone"
            dataKey="expenses"
            name="Expenses"
            stroke={CHART.expense}
            strokeWidth={2}
            fill="url(#analyticsSpendGrad)"
            dot={trend.points.length <= 12}
            activeDot={{ r: 4, fill: CHART.expense }}
            animationDuration={reduced ? 0 : 600}
          />
        </AreaChart>
      </ResponsiveContainer>
    </div>
  )
}
