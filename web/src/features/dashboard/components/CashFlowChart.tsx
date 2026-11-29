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
import { CHART, ChartTooltip } from './chartTheme'
import type { MonthBalance } from '../mockData'

interface CashFlowChartProps {
  month: MonthBalance
}

/** Cash flow — income vs expenses across the month's weeks. */
export function CashFlowChart({ month }: CashFlowChartProps) {
  const reduced = usePrefersReducedMotion()

  return (
    <div className="h-72 w-full">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart
          data={month.cashFlow}
          margin={{ top: 8, right: 8, left: 4, bottom: 0 }}
          barCategoryGap="28%"
          barGap="18%"
        >
          <CartesianGrid vertical={false} stroke={CHART.grid} strokeDasharray="3 3" />
          <XAxis
            dataKey="day"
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
