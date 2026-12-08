import { useMemo, useState } from 'react'
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'
import { formatINR, formatINRCompact } from '../../../lib/format'
import { categoryIcon } from '../../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import { usePrefersReducedMotion } from '../../../lib/usePrefersReducedMotion'
import { CATEGORY_COLORS } from '../../dashboard/components/chartTheme'
import type { CategoryExpense } from '../../../lib/analytics'
import type { Category } from '../../categories/types'

interface CategoryAnalysisChartProps {
  categories: CategoryExpense[]
  totalExpenses: number
  catalog?: readonly Category[]
}

interface SliceEntry extends CategoryExpense {
  color: string
  displayName: string
}

function CategoryTooltip(props: { active?: boolean; payload?: { payload: SliceEntry }[] }) {
  const { active, payload } = props
  const entry = active && payload && payload.length ? payload[0].payload : null
  if (!entry) return null

  return (
    <div className="rounded-xl border border-border bg-surface-2/95 p-3 shadow-xl shadow-black/30 backdrop-blur-sm">
      <div className="flex items-center gap-1.5 text-xs font-medium text-foreground">
        <span className="size-2 rounded-full" style={{ backgroundColor: entry.color }} aria-hidden="true" />
        {entry.displayName}
      </div>
      <p className="mt-1.5 text-lg font-semibold tabular-nums text-foreground">
        {formatINR(entry.amount)}
      </p>
      <p className="text-[11px] tabular-nums text-faint">
        {entry.percent.toFixed(1)}% · {entry.transactionCount}{' '}
        {entry.transactionCount === 1 ? 'expense' : 'expenses'}
      </p>
    </div>
  )
}

/** Category-wise debit expense donut + ranked breakdown list. */
export function CategoryAnalysisChart({
  categories,
  totalExpenses,
  catalog = BUILT_IN_CATEGORIES,
}: CategoryAnalysisChartProps) {
  const reduced = usePrefersReducedMotion()
  const [hovered, setHovered] = useState<number | null>(null)

  const data: SliceEntry[] = useMemo(
    () =>
      categories.map((c, i) => ({
        ...c,
        color: CATEGORY_COLORS[i % CATEGORY_COLORS.length],
        displayName: resolveCategory(c.category, catalog).name,
      })),
    [categories, catalog],
  )

  if (data.length === 0) {
    return (
      <div className="flex h-56 items-center justify-center rounded-xl border border-border bg-surface-2/40 px-4 text-center text-sm text-faint">
        No expense transactions in this period
      </div>
    )
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)] lg:items-center">
      <div className="relative mx-auto h-56 w-full max-w-[16rem]">
        <ResponsiveContainer width="100%" height="100%">
          <PieChart>
            <Pie
              data={data}
              dataKey="amount"
              nameKey="displayName"
              innerRadius="68%"
              outerRadius="96%"
              paddingAngle={2}
              stroke="none"
              onMouseEnter={(_, i) => setHovered(i)}
              onMouseLeave={() => setHovered(null)}
              animationDuration={reduced ? 0 : 700}
            >
              {data.map((d, i) => (
                <Cell
                  key={d.category}
                  fill={d.color}
                  stroke={hovered === i ? 'rgba(255,255,255,0.55)' : 'transparent'}
                  strokeWidth={hovered === i ? 1.5 : 0}
                  style={{
                    transition: 'opacity 150ms ease',
                    opacity: hovered !== null && hovered !== i ? 0.4 : 1,
                  }}
                  onMouseEnter={() => setHovered(i)}
                  onMouseLeave={() => setHovered(null)}
                />
              ))}
            </Pie>
            <Tooltip content={<CategoryTooltip />} />
          </PieChart>
        </ResponsiveContainer>
        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-faint">Total spent</span>
          <span className="mt-0.5 font-display text-2xl font-medium tabular-nums text-foreground">
            {formatINRCompact(totalExpenses)}
          </span>
        </div>
      </div>

      <ul className="flex flex-col gap-1.5">
        {data.map((d, i) => {
          const resolved = resolveCategory(d.category, catalog)
          const Icon = categoryIcon(resolved.iconKey)
          const isActive = hovered === i
          return (
            <li
              key={d.category}
              className={`flex items-center justify-between gap-3 rounded-lg px-2.5 py-2 text-sm transition-colors ${
                isActive ? 'bg-surface-2' : ''
              }`}
              onMouseEnter={() => setHovered(i)}
              onMouseLeave={() => setHovered(null)}
            >
              <span className="flex min-w-0 items-center gap-2.5">
                <span className="size-2.5 shrink-0 rounded-full" style={{ backgroundColor: d.color }} aria-hidden="true" />
                <Icon className="size-3.5 shrink-0 text-faint" aria-hidden="true" />
                <span className="truncate text-foreground">{d.displayName}</span>
              </span>
              <span className="flex shrink-0 items-baseline gap-3 tabular-nums">
                <span className="text-xs text-faint">{d.percent.toFixed(1)}%</span>
                <span className="font-medium text-foreground">{formatINR(d.amount)}</span>
              </span>
            </li>
          )
        })}
      </ul>
    </div>
  )
}
