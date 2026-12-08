import { ArrowUpRight, PiggyBank } from 'lucide-react'
import { formatINR } from '../../../lib/format'
import { categoryIcon } from '../../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import { deriveBudgetProgress, summarizeBudgets } from '../../../lib/budgetProgress'
import type { Budget, BudgetStatus } from '../../budgets/types'
import type { Category } from '../../categories/types'
import type { MockTransaction } from '../mockData'

const STATUS_STYLE: Record<BudgetStatus, { label: string; badgeClass: string; barClass: string }> = {
  on_track: {
    label: 'On track',
    badgeClass: 'border-pos/25 bg-pos/10 text-pos',
    barClass: 'bg-pos',
  },
  warning: {
    label: 'Near limit',
    badgeClass: 'border-warn/30 bg-warn/15 text-warn',
    barClass: 'bg-warn',
  },
  exceeded: {
    label: 'Overspent',
    badgeClass: 'border-neg/30 bg-neg/15 text-neg',
    barClass: 'bg-neg',
  },
}

interface BudgetsOverviewProps {
  budgets: Budget[]
  transactions: MockTransaction[]
  categories?: readonly Category[]
  monthKey: string
  monthLabel: string
  onViewBudgets?: () => void
}

/** Phase 6 — Dashboard budgets overview synchronized with AppShell budgets & transactions. */
export function BudgetsOverview({
  budgets,
  transactions,
  categories = BUILT_IN_CATEGORIES,
  monthKey,
  monthLabel,
  onViewBudgets,
}: BudgetsOverviewProps) {
  const progress = deriveBudgetProgress(budgets, transactions, monthKey)
  const summary = summarizeBudgets(progress)

  if (progress.length === 0) {
    return (
      <div className="flex flex-col items-center rounded-xl border border-border bg-surface-2/40 px-4 py-8 text-center">
        <span className="grid size-10 place-items-center rounded-xl border border-border bg-surface text-accent">
          <PiggyBank className="size-5" />
        </span>
        <p className="mt-3 text-sm font-medium text-foreground">No budgets for {monthLabel}</p>
        <p className="mt-1 max-w-sm text-xs text-muted">
          Create category limits to track monthly spending and catch overspending early.
        </p>
        {onViewBudgets && (
          <button
            type="button"
            onClick={onViewBudgets}
            className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-accent px-3.5 py-2 text-xs font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            Set up budgets
          </button>
        )}
      </div>
    )
  }

  return (
    <div className="flex flex-col">
      {/* Monthly aggregate bar */}
      <div className="mb-4 flex flex-wrap items-baseline justify-between gap-2 rounded-xl border border-border bg-surface-2/40 px-4 py-3">
        <div className="flex items-baseline gap-2">
          <span className="font-display text-lg font-medium tabular-nums text-foreground">
            {formatINR(summary.totalSpent)}
          </span>
          <span className="text-xs tabular-nums text-faint">
            of {formatINR(summary.totalLimit)} budgeted
          </span>
        </div>
        <div className="flex items-center gap-3 text-xs tabular-nums">
          <span className="text-muted">{summary.percentUsed.toFixed(1)}% used</span>
          {summary.exceededCount > 0 && (
            <span className="font-medium text-neg">{summary.exceededCount} overspent</span>
          )}
          {summary.warningCount > 0 && (
            <span className="font-medium text-warn">{summary.warningCount} near limit</span>
          )}
        </div>
      </div>

      {/* Category budget rows */}
      <ul className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {progress.map((item) => {
          const resolved = resolveCategory(item.category, categories)
          const Icon = categoryIcon(resolved.iconKey)
          const style = STATUS_STYLE[item.status]
          const over = item.remaining < 0

          return (
            <li
              key={item.id}
              className="rounded-xl border border-border bg-surface-2/40 p-3.5 transition-colors hover:bg-surface-2"
            >
              <div className="flex items-center justify-between gap-2">
                <span className="flex min-w-0 items-center gap-2.5">
                  <span
                    className={`grid size-8 shrink-0 place-items-center rounded-lg ${resolved.accentClass}`}
                    aria-hidden="true"
                  >
                    <Icon className="size-3.5" />
                  </span>
                  <span className="truncate text-sm font-medium text-foreground">{resolved.name}</span>
                </span>
                <span
                  className={`shrink-0 rounded-full border px-2 py-0.5 text-[11px] font-medium ${style.badgeClass}`}
                >
                  {style.label}
                </span>
              </div>

              <div className="mt-3 flex items-baseline justify-between gap-2 text-xs">
                <span className="font-semibold tabular-nums text-foreground">
                  {formatINR(item.spent)}
                </span>
                <span className="tabular-nums text-faint">of {formatINR(item.limit)}</span>
              </div>

              <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-surface-3">
                <div
                  className={`h-full rounded-full transition-all ${style.barClass}`}
                  style={{ width: `${Math.min(item.percentUsed, 100)}%` }}
                  role="progressbar"
                  aria-label={`${item.category} budget usage`}
                  aria-valuenow={
                    Number.isFinite(item.percentUsed)
                      ? Math.max(0, Math.min(Math.round(item.percentUsed), 100))
                      : 0
                  }
                  aria-valuetext={`${(Number.isFinite(item.percentUsed) && item.percentUsed >= 0 ? item.percentUsed : 0).toFixed(1)}% used`}
                  aria-valuemin={0}
                  aria-valuemax={100}
                />
              </div>

              <div className="mt-2 flex items-center justify-between gap-2 text-[11px]">
                <span className={over ? 'font-medium text-neg' : 'text-muted'}>
                  {over
                    ? `Over by ${formatINR(Math.abs(item.remaining))}`
                    : `${formatINR(item.remaining)} left`}
                </span>
                <span className="tabular-nums text-faint">{item.percentUsed.toFixed(1)}%</span>
              </div>
            </li>
          )
        })}
      </ul>

      <button
        type="button"
        onClick={onViewBudgets}
        className="mt-3 inline-flex items-center justify-center gap-1.5 self-center rounded-lg px-3 py-2 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
      >
        <ArrowUpRight className="size-3.5" aria-hidden="true" />
        Manage budgets
      </button>
    </div>
  )
}
