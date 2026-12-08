/** Persisted monthly category budget. */
export interface Budget {
  id: string
  /** Calendar month key in YYYY-MM format, e.g. "2026-11". */
  month: string
  /** Expense category name (must not be "Income"). */
  category: string
  /** Monthly spending limit in INR (> 0, up to 2 decimal places). */
  limit: number
}

export type BudgetStatus = 'on_track' | 'warning' | 'exceeded'

/** Budget enriched with derived spending progress for its month & category. */
export interface BudgetProgress extends Budget {
  spent: number
  remaining: number
  percentUsed: number
  status: BudgetStatus
  transactionCount: number
}

/** Aggregate monthly summary across all active budgets in a month. */
export interface BudgetSummary {
  totalLimit: number
  totalSpent: number
  totalRemaining: number
  percentUsed: number
  warningCount: number
  exceededCount: number
}
