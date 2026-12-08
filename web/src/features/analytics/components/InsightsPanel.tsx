import { Award, Calendar, Flame, TrendingUp } from 'lucide-react'
import { formatINR, formatPercent, formatShortDate, formatSignedINR } from '../../../lib/format'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import type { AnalyticsInsights } from '../../../lib/analytics'
import type { Category } from '../../categories/types'

interface InsightsPanelProps {
  insights: AnalyticsInsights
  categories?: readonly Category[]
}

/** Deterministic financial insights derived from live transactions. */
export function InsightsPanel({
  insights,
  categories = BUILT_IN_CATEGORIES,
}: InsightsPanelProps) {
  const { topCategory, largestExpense, averageDailySpend, activeSpendingDays, monthOverMonth } =
    insights

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <article className="rounded-2xl border border-border bg-surface p-5">
        <div className="flex items-center justify-between gap-2">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Top category</p>
          <span className="grid size-8 place-items-center rounded-lg bg-accent/10 text-accent" aria-hidden="true">
            <Award className="size-4" />
          </span>
        </div>
        {topCategory ? (
          <>
            <p className="mt-3 truncate font-display text-lg font-medium text-foreground">
              {resolveCategory(topCategory.category, categories).name}
            </p>
            <p className="mt-1 text-xs tabular-nums text-muted">
              {formatINR(topCategory.amount)} · {topCategory.percent.toFixed(1)}% of spend
            </p>
          </>
        ) : (
          <>
            <p className="mt-3 font-display text-lg font-medium text-foreground">—</p>
            <p className="mt-1 text-xs text-faint">No expenses in period</p>
          </>
        )}
      </article>

      <article className="rounded-2xl border border-border bg-surface p-5">
        <div className="flex items-center justify-between gap-2">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Largest expense</p>
          <span className="grid size-8 place-items-center rounded-lg bg-neg/10 text-neg" aria-hidden="true">
            <Flame className="size-4" />
          </span>
        </div>
        {largestExpense ? (
          <>
            <p className="mt-3 truncate font-display text-lg font-medium text-foreground">
              {largestExpense.merchant}
            </p>
            <p className="mt-1 text-xs tabular-nums text-muted">
              {formatINR(largestExpense.amount)} · {formatShortDate(largestExpense.date)}
            </p>
          </>
        ) : (
          <>
            <p className="mt-3 font-display text-lg font-medium text-foreground">—</p>
            <p className="mt-1 text-xs text-faint">No expenses in period</p>
          </>
        )}
      </article>

      <article className="rounded-2xl border border-border bg-surface p-5">
        <div className="flex items-center justify-between gap-2">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Avg. daily spend</p>
          <span className="grid size-8 place-items-center rounded-lg bg-info/10 text-info" aria-hidden="true">
            <Calendar className="size-4" />
          </span>
        </div>
        <p className="mt-3 font-display text-lg font-medium tabular-nums text-foreground">
          {activeSpendingDays > 0 ? formatINR(averageDailySpend) : '—'}
        </p>
        <p className="mt-1 text-xs tabular-nums text-muted">
          Across {activeSpendingDays} active {activeSpendingDays === 1 ? 'day' : 'days'}
        </p>
      </article>

      <article className="rounded-2xl border border-border bg-surface p-5">
        <div className="flex items-center justify-between gap-2">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Month-over-month</p>
          <span className="grid size-8 place-items-center rounded-lg bg-pos/10 text-pos" aria-hidden="true">
            <TrendingUp className="size-4" />
          </span>
        </div>
        {monthOverMonth ? (
          <>
            <p
              className={`mt-3 font-display text-lg font-medium tabular-nums ${
                monthOverMonth.deltaAmount <= 0 ? 'text-pos' : 'text-neg'
              }`}
            >
              {monthOverMonth.deltaPercent !== null
                ? formatPercent(monthOverMonth.deltaPercent)
                : formatSignedINR(Math.abs(monthOverMonth.deltaAmount), monthOverMonth.deltaAmount >= 0)}
            </p>
            <p className="mt-1 text-xs text-muted">
              {monthOverMonth.previousMonth} → {monthOverMonth.currentMonth} spend
            </p>
          </>
        ) : (
          <>
            <p className="mt-3 font-display text-lg font-medium text-foreground">—</p>
            <p className="mt-1 text-xs text-faint">Select 2+ months to compare</p>
          </>
        )}
      </article>
    </div>
  )
}
