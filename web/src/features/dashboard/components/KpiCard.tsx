import { ArrowDownRight, ArrowUpRight, type LucideIcon } from 'lucide-react'
import { formatINRCompact, formatPercent } from '../../../lib/format'
import { Sparkline } from './Sparkline'

interface KpiCardProps {
  label: string
  value: number
  trend: number
  spark: number[]
  /** Tailwind accent color class for the icon chip (kept in the theme family). */
  accentClass: string
  /** Tailwind text color class for the trend value. */
  trendClass: string
  icon: LucideIcon
  hidden: boolean
}

/**
 * A single KPI card: label, INR value, contextual trend and a tiny sparkline.
 * Value formatting is hidden together via the dashboard-wide visibility toggle.
 */
export function KpiCard({
  label,
  value,
  trend,
  spark,
  accentClass,
  trendClass,
  icon: Icon,
  hidden,
}: KpiCardProps) {
  const up = trend >= 0

  return (
    <article className="flex flex-col gap-4 rounded-2xl border border-border bg-surface p-5">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2.5">
          <span className={`grid size-8 place-items-center rounded-lg ${accentClass}`}>
            <Icon className="size-4" />
          </span>
          <span className="text-sm font-medium text-muted">{label}</span>
        </div>
        <Sparkline data={spark} colorClass="text-muted" />
      </div>

      <div>
        <p className="font-display text-2xl font-medium tracking-tight tabular-nums text-foreground">
          {hidden ? '₹ •••••' : formatINRCompact(value)}
        </p>
      </div>

      <div className="mt-auto flex items-center gap-2 border-t border-border pt-3">
        <span className={`inline-flex items-center gap-0.5 text-xs font-medium tabular-nums ${trendClass}`}>
          {up ? <ArrowUpRight className="size-3.5" /> : <ArrowDownRight className="size-3.5" />}
          {formatPercent(trend)}
        </span>
        <span className="text-xs text-faint">vs last month</span>
      </div>
    </article>
  )
}
