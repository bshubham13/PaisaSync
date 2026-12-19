import { useMemo, useState } from 'react'
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'
import { formatINR, formatINRCompact } from '../../../lib/format'
import { usePrefersReducedMotion } from '../../../lib/usePrefersReducedMotion'
import { CATEGORY_COLORS } from './chartTheme'

export interface SpendingCategoryEntry {
  name: string
  value: number
}

interface SpendingBreakdownProps {
  categories: readonly SpendingCategoryEntry[]
}

interface DonutEntry {
  name: string
  value: number
  color: string
  pct: number
}

/** Donut-specific tooltip: colour dot, category, share and exact amount. */
function DonutTooltip(props: { active?: boolean; payload?: { payload: DonutEntry }[] }) {
  const { active, payload } = props
  const entry = active && payload && payload.length ? payload[0].payload : null
  if (!entry) return null

  return (
    <div className="rounded-xl border border-border bg-surface-2/95 p-3 shadow-xl shadow-black/30 backdrop-blur-sm">
      <div className="flex items-center gap-1.5 text-xs font-medium text-foreground">
        <span className="size-2 rounded-full" style={{ backgroundColor: entry.color }} aria-hidden="true" />
        {entry.name}
      </div>
      <p className="mt-1.5 text-lg font-semibold tabular-nums text-foreground">
        {formatINR(entry.value)}
      </p>
      <p className="text-[11px] tabular-nums text-faint">{entry.pct.toFixed(1)}% of total spend</p>
    </div>
  )
}

/** Spending breakdown — category donut with a ranked legend. */
export function SpendingBreakdown({ categories }: SpendingBreakdownProps) {
  const reduced = usePrefersReducedMotion()
  const [hovered, setHovered] = useState<number | null>(null)

  const total = useMemo(
    () => categories.reduce((sum, c) => sum + c.value, 0),
    [categories],
  )

  const data: DonutEntry[] = useMemo(
    () =>
      total > 0
        ? categories.map((c, i) => ({
            ...c,
            color: CATEGORY_COLORS[i % CATEGORY_COLORS.length],
            pct: (c.value / total) * 100,
          }))
        : [],
    [categories, total],
  )

  if (data.length === 0) {
    return (
      <div className="grid h-56 w-full place-items-center text-sm text-muted">
        No expenses recorded for this period.
      </div>
    )
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)] lg:items-center">
      {/* Donut */}
      <div className="relative mx-auto h-56 w-full max-w-[16rem]">
        <ResponsiveContainer width="100%" height="100%">
          <PieChart>
            <Pie
              data={data}
              dataKey="value"
              nameKey="name"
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
                  key={d.name}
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
            <Tooltip content={<DonutTooltip />} />
          </PieChart>
        </ResponsiveContainer>
        {/* Centre total */}
        <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-faint">Total spent</span>
          <span className="mt-0.5 font-display text-2xl font-medium tabular-nums text-foreground">
            {formatINRCompact(total)}
          </span>
        </div>
      </div>

      {/* Legend / ranked list */}
      <ul className="flex flex-col gap-1.5">
        {data.map((d, i) => {
          const isTop = i === 0
          const isActive = hovered === i
          return (
            <li
              key={d.name}
              className={`flex items-center justify-between gap-3 rounded-lg px-2.5 py-2 text-sm transition-colors ${
                isActive ? 'bg-surface-2' : ''
              } ${isTop ? 'border border-accent/20 bg-accent/5' : ''}`}
              onMouseEnter={() => setHovered(i)}
              onMouseLeave={() => setHovered(null)}
            >
              <span className="flex min-w-0 items-center gap-2.5">
                <span className="size-2.5 shrink-0 rounded-full" style={{ backgroundColor: d.color }} aria-hidden="true" />
                <span className="truncate text-foreground">{d.name}</span>
                {isTop && (
                  <span className="rounded-full bg-accent/15 px-1.5 py-px text-[10px] font-semibold uppercase tracking-wide text-accent">
                    Top
                  </span>
                )}
              </span>
              <span className="flex shrink-0 items-baseline gap-2 tabular-nums">
                <span className="font-semibold text-foreground">{formatINR(d.value)}</span>
                <span className="w-11 text-right text-xs text-faint">{d.pct.toFixed(1)}%</span>
              </span>
            </li>
          )
        })}
      </ul>
    </div>
  )
}
