import { formatINR } from '../../../lib/format'

/** Chart colors — mirror the theme tokens (Quiet Money). Kept as concrete
 *  hex so Recharts/SVG can consume them; values match --color-* in theme.css. */
export const CHART = {
  income: '#34b58d',
  expense: '#e06b5a',
  grid: '#272b34',
  axis: '#6c7280',
} as const

/** Ordered categorical palette for the donut (gold, sky, periwinkle, lilac,
 *  teal, muted, strong-border). Assigned by category order in the data. */
export const CATEGORY_COLORS = [
  '#e8b15c',
  '#6fb7c9',
  '#8b96f5',
  '#b98ae6',
  '#34b58d',
  '#525a66',
  '#343b47',
] as const

interface TooltipEntry {
  name?: string
  value?: number | string
  color?: string
  fill?: string
  dataKey?: string | number
}

export interface ChartTooltipProps {
  active?: boolean
  label?: string | number
  payload?: TooltipEntry[]
  /** When set, each row's label is prefixed with this accessor's friendly name. */
  invertName?: boolean
}

/**
 * Shared dark tooltip card used by every Recharts chart in the dashboard.
 * Shows exact INR-formatted values.
 */
export function ChartTooltip({ active, label, payload, invertName }: ChartTooltipProps) {
  if (!active || !payload || payload.length === 0) return null

  return (
    <div className="rounded-xl border border-border bg-surface-2/95 p-3 shadow-xl shadow-black/30 backdrop-blur-sm">
      {label !== undefined && label !== '' && (
        <p className="mb-1.5 text-[11px] font-semibold uppercase tracking-wider text-faint">
          {label}
        </p>
      )}
      <div className="space-y-1">
        {payload.map((entry, i) => {
          const color = entry.color || entry.fill || CHART.income
          const name = invertName ? entry.dataKey : entry.name
          const isNumber = typeof entry.value === 'number'
          return (
            <div key={i} className="flex items-center justify-between gap-4">
              <span className="flex items-center gap-1.5 text-xs text-muted">
                <span
                  className="size-2 rounded-full"
                  style={{ backgroundColor: color }}
                  aria-hidden="true"
                />
                {name}
              </span>
              <span className="text-xs font-semibold tabular-nums text-foreground">
                {isNumber ? formatINR(entry.value as number) : String(entry.value)}
              </span>
            </div>
          )
        })}
      </div>
    </div>
  )
}
