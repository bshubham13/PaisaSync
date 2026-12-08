import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { formatINRCompact } from '../../../lib/format'
import { usePrefersReducedMotion } from '../../../lib/usePrefersReducedMotion'
import { CHART, ChartTooltip } from '../../dashboard/components/chartTheme'
import type { MonthlyComparisonPoint } from '../../../lib/analytics'

interface MonthlyComparisonChartProps {
  data: MonthlyComparisonPoint[]
}

/** Chronological monthly income vs. expenses bar chart. */
export function MonthlyComparisonChart({ data }: MonthlyComparisonChartProps) {
  const reduced = usePrefersReducedMotion()

  if (data.length === 0) {
    return (
      <div className="flex h-72 items-center justify-center rounded-xl border border-border bg-surface-2/40 px-4 text-center text-sm text-faint">
        No monthly activity in this period
      </div>
    )
  }

  return (
    <div className="h-72 w-full">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart
          data={data}
          margin={{ top: 8, right: 8, left: 4, bottom: 0 }}
          barCategoryGap="28%"
          barGap="18%"
        >
          <CartesianGrid vertical={false} stroke={CHART.grid} strokeDasharray="3 3" />
          <XAxis
            dataKey="label"
            axisLine={false}
            tickLine={false}
            tick={{ fill: CHART.axis, fontSize: 12 }}
            dy={8}
          />
          <YAxis
            axisLine={false}
            tickLine={false}
            width={52}
            tick={{ fill: CHART.axis, fontSize: 11 }}
            tickFormatter={(v: number) => formatINRCompact(v)}
          />
          <Tooltip
            cursor={{ fill: 'rgba(255,255,255,0.04)' }}
            content={<ChartTooltip />}
          />
          <Bar
            dataKey="income"
            name="Income"
            fill={CHART.income}
            radius={[4, 4, 0, 0]}
            maxBarSize={26}
            animationDuration={reduced ? 0 : 600}
          />
          <Bar
            dataKey="expenses"
            name="Expenses"
            fill={CHART.expense}
            radius={[4, 4, 0, 0]}
            maxBarSize={26}
            animationDuration={reduced ? 0 : 600}
          />
        </BarChart>
      </ResponsiveContainer>
    </div>
  )
}
