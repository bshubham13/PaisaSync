import { useMemo, useState } from 'react'
import { ChevronLeft, ChevronRight, Pencil, PiggyBank, Plus, Trash2 } from 'lucide-react'
import { formatINR } from '../../lib/format'
import { categoryIcon } from '../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../lib/categoryCatalog'
import { deriveBudgetProgress, summarizeBudgets } from '../../lib/budgetProgress'
import type { MockTransaction } from '../dashboard/mockData'
import type { Category } from '../categories/types'
import type { Budget, BudgetProgress, BudgetStatus } from './types'
import { BudgetForm, type BudgetFormValues } from './components/BudgetForm'
import { DeleteBudgetDialog } from './components/DeleteBudgetDialog'

const monthFormatter = new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric' })

function currentLocalMonthKey(): string {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  return `${y}-${m}`
}

function shiftMonthKey(monthKey: string, delta: number): string {
  const [yStr, mStr] = monthKey.split('-')
  const d = new Date(Number(yStr), Number(mStr) - 1 + delta, 1)
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  return `${y}-${m}`
}

function formatMonthLabel(monthKey: string): string {
  const [yStr, mStr] = monthKey.split('-')
  const d = new Date(Number(yStr), Number(mStr) - 1, 1)
  if (Number.isNaN(d.getTime())) return monthKey
  return monthFormatter.format(d)
}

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

interface BudgetsPageProps {
  budgets: Budget[]
  transactions: MockTransaction[]
  categories?: readonly Category[]
  /** Optional server-derived budget progress items (API mode). */
  budgetProgressOverride?: BudgetProgress[]
  onAddBudget: (values: BudgetFormValues) => void
  onUpdateBudget: (id: string, values: BudgetFormValues) => void
  onDeleteBudget: (id: string) => void
}

/** Phase 6 — Monthly category budgets with live progress, alerts, and localStorage persistence. */
export function BudgetsPage({
  budgets,
  transactions,
  categories = BUILT_IN_CATEGORIES,
  budgetProgressOverride,
  onAddBudget,
  onUpdateBudget,
  onDeleteBudget,
}: BudgetsPageProps) {
  const [monthKey, setMonthKey] = useState(currentLocalMonthKey)
  const [showAdd, setShowAdd] = useState(false)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [deletingId, setDeletingId] = useState<string | null>(null)

  const progress = useMemo(
    () =>
      budgetProgressOverride
        ? budgetProgressOverride.filter((b) => b.month === monthKey)
        : deriveBudgetProgress(budgets, transactions, monthKey),
    [budgetProgressOverride, budgets, transactions, monthKey],
  )
  const summary = useMemo(() => summarizeBudgets(progress), [progress])

  const monthLabel = formatMonthLabel(monthKey)
  const editingBudget = budgets.find((b) => b.id === editingId) ?? null
  const deletingBudget = progress.find((b) => b.id === deletingId) ?? null

  const summaryBarClass =
    summary.percentUsed > 100
      ? 'bg-neg'
      : summary.percentUsed >= 80
        ? 'bg-warn'
        : 'bg-pos'

  return (
    <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      {/* Month selector & Add CTA */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div
          className="inline-flex items-center gap-1 self-start rounded-xl border border-border bg-surface p-1"
          role="group"
          aria-label="Budget month"
        >
          <button
            type="button"
            onClick={() => setMonthKey((m) => shiftMonthKey(m, -1))}
            aria-label="Previous month"
            className="grid size-8 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            <ChevronLeft className="size-4" />
          </button>
          <span className="min-w-32 px-2 text-center text-sm font-medium tabular-nums text-foreground">
            {monthLabel}
          </span>
          <button
            type="button"
            onClick={() => setMonthKey((m) => shiftMonthKey(m, 1))}
            aria-label="Next month"
            className="grid size-8 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            <ChevronRight className="size-4" />
          </button>
        </div>

        <button
          type="button"
          onClick={() => setShowAdd(true)}
          className="inline-flex items-center justify-center gap-1.5 self-start rounded-xl bg-accent px-4 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent sm:self-auto"
        >
          <Plus className="size-4" aria-hidden="true" />
          Add budget
        </button>
      </div>

      {/* Monthly summary card when budgets exist */}
      {progress.length > 0 && (
        <section className="mt-6 rounded-2xl border border-border bg-surface p-6">
          <div className="grid gap-6 sm:grid-cols-3">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-faint">Total budgeted</p>
              <p className="mt-1 font-display text-2xl font-medium tracking-tight tabular-nums text-foreground sm:text-3xl">
                {formatINR(summary.totalLimit)}
              </p>
            </div>
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-faint">Spent so far</p>
              <p className="mt-1 font-display text-2xl font-medium tracking-tight tabular-nums text-foreground sm:text-3xl">
                {formatINR(summary.totalSpent)}
              </p>
            </div>
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-faint">
                {summary.totalRemaining < 0 ? 'Overspent' : 'Remaining'}
              </p>
              <p
                className={`mt-1 font-display text-2xl font-medium tracking-tight tabular-nums sm:text-3xl ${
                  summary.totalRemaining < 0 ? 'text-neg' : 'text-pos'
                }`}
              >
                {formatINR(Math.abs(summary.totalRemaining))}
              </p>
            </div>
          </div>

          <div className="mt-5">
            <div className="h-2 w-full overflow-hidden rounded-full bg-surface-3">
              <div
                className={`h-full rounded-full transition-all ${summaryBarClass}`}
                style={{ width: `${Math.min(summary.percentUsed, 100)}%` }}
                role="progressbar"
                aria-label="Overall monthly budget usage"
                aria-valuenow={
                  Number.isFinite(summary.percentUsed)
                    ? Math.max(0, Math.min(Math.round(summary.percentUsed), 100))
                    : 0
                }
                aria-valuetext={`${(Number.isFinite(summary.percentUsed) && summary.percentUsed >= 0 ? summary.percentUsed : 0).toFixed(1)}% used`}
                aria-valuemin={0}
                aria-valuemax={100}
              />
            </div>
            <div className="mt-2 flex flex-wrap items-center justify-between gap-2 text-xs text-faint">
              <span className="tabular-nums">{summary.percentUsed.toFixed(1)}% of monthly budget used</span>
              {(summary.warningCount > 0 || summary.exceededCount > 0) && (
                <span className="flex items-center gap-3">
                  {summary.warningCount > 0 && (
                    <span className="text-warn">{summary.warningCount} near limit</span>
                  )}
                  {summary.exceededCount > 0 && (
                    <span className="text-neg">{summary.exceededCount} overspent</span>
                  )}
                </span>
              )}
            </div>
          </div>
        </section>
      )}

      {/* Empty state or category budget cards */}
      {progress.length === 0 ? (
        <section className="mt-6 flex flex-col items-center rounded-2xl border border-border bg-surface px-6 py-16 text-center">
          <span className="grid size-14 place-items-center rounded-2xl border border-border bg-surface-2 text-accent">
            <PiggyBank className="size-6" />
          </span>
          <h2 className="mt-5 font-display text-xl font-medium tracking-tight text-foreground">
            No budgets for {monthLabel}
          </h2>
          <p className="mt-2 max-w-md text-sm leading-relaxed text-muted">
            Set monthly spending limits by category to track progress and catch overspending early.
          </p>
          <button
            type="button"
            onClick={() => setShowAdd(true)}
            className="mt-6 inline-flex items-center gap-1.5 rounded-xl bg-accent px-4 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            <Plus className="size-4" aria-hidden="true" />
            Add a budget
          </button>
        </section>
      ) : (
        <ul className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {progress.map((item) => {
            const resolved = resolveCategory(item.category, categories)
            const Icon = categoryIcon(resolved.iconKey)
            const style = STATUS_STYLE[item.status]
            const over = item.remaining < 0

            return (
              <li
                key={item.id}
                className="flex flex-col justify-between rounded-2xl border border-border bg-surface p-5 transition-colors hover:border-border-strong"
              >
                <div>
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex min-w-0 items-center gap-3">
                      <span
                        className={`grid size-10 shrink-0 place-items-center rounded-xl ${resolved.accentClass}`}
                        aria-hidden="true"
                      >
                        <Icon className="size-4" />
                      </span>
                      <div className="min-w-0">
                        <h3 className="truncate text-base font-medium text-foreground">
                          {resolved.name}
                        </h3>
                        <p className="text-xs text-faint">
                          {item.transactionCount}{' '}
                          {item.transactionCount === 1 ? 'expense' : 'expenses'}
                        </p>
                      </div>
                    </div>

                    <span
                      className={`shrink-0 rounded-full border px-2.5 py-0.5 text-[11px] font-medium ${style.badgeClass}`}
                    >
                      {style.label}
                    </span>
                  </div>

                  <div className="mt-5 flex items-baseline justify-between gap-2">
                    <p className="font-display text-2xl font-medium tracking-tight tabular-nums text-foreground">
                      {formatINR(item.spent)}
                    </p>
                    <p className="text-xs tabular-nums text-faint">of {formatINR(item.limit)}</p>
                  </div>

                  <div className="mt-3 h-2 w-full overflow-hidden rounded-full bg-surface-3">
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

                  <div className="mt-2.5 flex items-center justify-between gap-2 text-xs">
                    <span className={`font-medium tabular-nums ${over ? 'text-neg' : 'text-muted'}`}>
                      {over
                        ? `Over by ${formatINR(Math.abs(item.remaining))}`
                        : `${formatINR(item.remaining)} left`}
                    </span>
                    <span className="tabular-nums text-faint">{item.percentUsed.toFixed(1)}%</span>
                  </div>
                </div>

                <div className="mt-5 flex items-center gap-2 border-t border-border pt-4">
                  <button
                    type="button"
                    onClick={() => setEditingId(item.id)}
                    className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg border border-border px-3 py-1.5 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
                  >
                    <Pencil className="size-3.5" aria-hidden="true" />
                    Edit
                  </button>
                  <button
                    type="button"
                    onClick={() => setDeletingId(item.id)}
                    aria-label={`Delete ${resolved.name} budget`}
                    className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-border px-3 py-1.5 text-xs font-medium text-muted transition-colors hover:border-neg/40 hover:bg-neg/10 hover:text-neg focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
                  >
                    <Trash2 className="size-3.5" aria-hidden="true" />
                    Delete
                  </button>
                </div>
              </li>
            )
          })}
        </ul>
      )}

      {showAdd && (
        <BudgetForm
          defaultMonth={monthKey}
          existingBudgets={budgets}
          categories={categories}
          onClose={() => setShowAdd(false)}
          onSubmit={(values) => {
            onAddBudget(values)
            setMonthKey(values.month)
            setShowAdd(false)
          }}
        />
      )}

      {editingBudget && (
        <BudgetForm
          initial={editingBudget}
          defaultMonth={monthKey}
          existingBudgets={budgets}
          categories={categories}
          onClose={() => setEditingId(null)}
          onSubmit={(values) => {
            onUpdateBudget(editingBudget.id, values)
            setMonthKey(values.month)
            setEditingId(null)
          }}
        />
      )}

      {deletingBudget && (
        <DeleteBudgetDialog
          budget={deletingBudget}
          categoryName={resolveCategory(deletingBudget.category, categories).name}
          monthLabel={monthLabel}
          onClose={() => setDeletingId(null)}
          onConfirm={(id) => {
            onDeleteBudget(id)
            setDeletingId(null)
          }}
        />
      )}
    </div>
  )
}
