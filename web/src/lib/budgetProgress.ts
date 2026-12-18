import type { Budget, BudgetProgress, BudgetStatus, BudgetSummary } from '../features/budgets/types'
import { resolveTransactionClassification, type MockTransaction } from '../features/dashboard/mockData'

/**
 * Returns the next sequential `b-N` id (`b-1`, `b-2`, ...).
 * Scans existing budgets for the highest numeric suffix and skips any
 * already-taken id so collisions are impossible.
 */
export function nextBudgetId(existing: Pick<Budget, 'id'>[]): string {
  let max = 0
  const taken = new Set<string>()

  for (const b of existing) {
    taken.add(b.id)
    const match = /^b-(\d+)$/.exec(b.id)
    if (!match) continue
    const n = parseInt(match[1], 10)
    if (n > max) max = n
  }

  let candidate = max
  do {
    candidate += 1
  } while (taken.has(`b-${candidate}`))

  return `b-${candidate}`
}

/**
 * Derives budget progress for all budgets in `monthKey` ("YYYY-MM") using
 * integer paise arithmetic so decimal INR values never drift.
 *
 * Rules:
 * - Only `debit` transactions matching `tx.date.slice(0, 7) === monthKey` count as spending.
 * - Both historical mock transactions and user-added transactions are included.
 * - Credits, refunds, and cashback do not reduce spending.
 * - Warning starts at >= 80% inclusive; exceeded is strictly > 100% (100% remains warning).
 */
export function deriveBudgetProgress(
  budgets: Budget[],
  transactions: MockTransaction[],
  monthKey: string,
): BudgetProgress[] {
  const monthBudgets = budgets.filter((b) => b.month === monthKey)
  if (monthBudgets.length === 0) return []

  const spentPaiseByCategory = new Map<string, number>()
  const txCountByCategory = new Map<string, number>()

  for (const tx of transactions) {
    if (resolveTransactionClassification(tx) !== 'EXPENSE') continue
    if (!tx.category) continue
    if (tx.date.slice(0, 7) !== monthKey) continue

    const paise = Math.round(tx.amount * 100)
    spentPaiseByCategory.set(tx.category, (spentPaiseByCategory.get(tx.category) ?? 0) + paise)
    txCountByCategory.set(tx.category, (txCountByCategory.get(tx.category) ?? 0) + 1)
  }

  return monthBudgets.map((budget) => {
    const limitPaise = Math.round(budget.limit * 100)
    const spentPaise = spentPaiseByCategory.get(budget.category) ?? 0
    const remainingPaise = limitPaise - spentPaise
    const percentUsed = limitPaise > 0 ? (spentPaise / limitPaise) * 100 : 0

    let status: BudgetStatus = 'on_track'
    if (spentPaise > limitPaise) {
      status = 'exceeded'
    } else if (spentPaise * 100 >= limitPaise * 80) {
      status = 'warning'
    }

    return {
      ...budget,
      spent: spentPaise / 100,
      remaining: remainingPaise / 100,
      percentUsed,
      status,
      transactionCount: txCountByCategory.get(budget.category) ?? 0,
    }
  })
}

/** Aggregates monthly totals across a list of derived `BudgetProgress` items in integer paise. */
export function summarizeBudgets(items: BudgetProgress[]): BudgetSummary {
  let totalLimitPaise = 0
  let totalSpentPaise = 0
  let warningCount = 0
  let exceededCount = 0

  for (const item of items) {
    totalLimitPaise += Math.round(item.limit * 100)
    totalSpentPaise += Math.round(item.spent * 100)
    if (item.status === 'warning') warningCount += 1
    else if (item.status === 'exceeded') exceededCount += 1
  }

  const totalRemainingPaise = totalLimitPaise - totalSpentPaise
  const percentUsed = totalLimitPaise > 0 ? (totalSpentPaise / totalLimitPaise) * 100 : 0

  return {
    totalLimit: totalLimitPaise / 100,
    totalSpent: totalSpentPaise / 100,
    totalRemaining: totalRemainingPaise / 100,
    percentUsed,
    warningCount,
    exceededCount,
  }
}
