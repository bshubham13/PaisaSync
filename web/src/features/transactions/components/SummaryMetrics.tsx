import { ArrowDownToLine, ArrowLeftRight, ArrowUpFromLine, type LucideIcon } from 'lucide-react'
import { formatINR } from '../../../lib/format'

interface StatData {
  label: string
  value: string
  icon: LucideIcon
  accentClass: string
}

interface SummaryMetricsProps {
  count: number
  income: number
  expenses: number
}

function StatCard({ label, value, icon: Icon, accentClass }: StatData) {
  return (
    <article className="flex items-center gap-3 rounded-2xl border border-border bg-surface p-4">
      <span className={`grid size-9 shrink-0 place-items-center rounded-xl ${accentClass}`}>
        <Icon className="size-4" aria-hidden="true" />
      </span>
      <div className="min-w-0">
        <p className="text-xs font-medium text-muted">{label}</p>
        <p className="truncate font-display text-lg font-medium tracking-tight tabular-nums text-foreground">
          {value}
        </p>
      </div>
    </article>
  )
}

/** Phase 3A — the three metrics that reflect the currently filtered/search result set. */
export function SummaryMetrics({ count, income, expenses }: SummaryMetricsProps) {
  const stats: StatData[] = [
    { label: 'Transactions', value: count.toLocaleString('en-IN'), icon: ArrowLeftRight, accentClass: 'bg-muted/15 text-muted' },
    { label: 'Income', value: formatINR(income), icon: ArrowDownToLine, accentClass: 'bg-pos/10 text-pos' },
    { label: 'Expenses', value: formatINR(expenses), icon: ArrowUpFromLine, accentClass: 'bg-neg/10 text-neg' },
  ]

  return (
    <div className="mt-6 -mx-4 flex snap-x snap-mandatory gap-4 overflow-x-auto px-4 pb-1 sm:mx-0 sm:grid sm:grid-cols-3 sm:gap-4 sm:overflow-visible sm:px-0 sm:pb-0">
      {stats.map((s) => (
        <div
          key={s.label}
          className="w-[82%] max-w-[19rem] shrink-0 snap-center sm:w-auto sm:max-w-none"
        >
          <StatCard {...s} />
        </div>
      ))}
    </div>
  )
}
