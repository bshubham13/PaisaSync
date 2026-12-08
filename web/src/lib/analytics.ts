import {
  resolveTransactionClassification,
  summarizeTransactions,
  type MockTransaction,
} from '../features/dashboard/mockData'
import { formatShortDate } from './format'

export type AnalyticsTimeframe = 'all' | '3m' | '6m' | '12m' | (string & {})

export interface FinancialOverview {
  income: number
  expenses: number
  savings: number
  /** Percentage of income saved (`savings / income * 100`), or `null` when income is 0. */
  savingsRate: number | null
  transactionCount: number
}

export interface CategoryExpense {
  category: string
  amount: number
  /** Share of total expenses (0..100); 0 when total expenses are 0. */
  percent: number
  transactionCount: number
}

export interface MonthlyComparisonPoint {
  monthKey: string
  label: string
  income: number
  expenses: number
  savings: number
}

export type TrendGranularity = 'daily' | 'monthly'

export interface SpendingTrendPoint {
  key: string
  label: string
  expenses: number
  transactionCount: number
}

export interface SpendingTrend {
  granularity: TrendGranularity
  points: SpendingTrendPoint[]
}

export interface AnalyticsInsights {
  topCategory: {
    category: string
    amount: number
    percent: number
  } | null
  largestExpense: {
    merchant: string
    category: string
    date: string
    amount: number
  } | null
  averageDailySpend: number
  activeSpendingDays: number
  monthOverMonth: {
    currentMonth: string
    previousMonth: string
    currentExpenses: number
    previousExpenses: number
    deltaAmount: number
    deltaPercent: number | null
  } | null
}

const MONTH_KEY_RE = /^\d{4}-(0[1-9]|1[0-2])$/
const shortMonthYear = new Intl.DateTimeFormat('en-IN', { month: 'short', year: 'numeric' })

function formatMonthShortLabel(monthKey: string): string {
  const [yStr, mStr] = monthKey.split('-')
  const d = new Date(Number(yStr), Number(mStr) - 1, 1)
  if (Number.isNaN(d.getTime())) return monthKey
  return shortMonthYear.format(d)
}

function shiftMonthKey(monthKey: string, delta: number): string {
  const [yStr, mStr] = monthKey.split('-')
  const d = new Date(Number(yStr), Number(mStr) - 1 + delta, 1)
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  return `${y}-${m}`
}

/** Returns unique valid `YYYY-MM` month keys present in `transactions`, sorted chronologically. */
export function getAvailableMonths(transactions: MockTransaction[]): string[] {
  const set = new Set<string>()
  for (const tx of transactions) {
    const monthKey = tx.date.slice(0, 7)
    if (MONTH_KEY_RE.test(monthKey)) {
      set.add(monthKey)
    }
  }
  return Array.from(set).sort((a, b) => a.localeCompare(b))
}

/** Filters transactions by timeframe using plain `YYYY-MM` string comparison (timezone-safe). */
export function filterTransactionsByTimeframe(
  transactions: MockTransaction[],
  timeframe: AnalyticsTimeframe,
): MockTransaction[] {
  if (timeframe === 'all') return transactions

  if (timeframe === '3m' || timeframe === '6m' || timeframe === '12m') {
    const months = getAvailableMonths(transactions)
    if (months.length === 0) return []
    const latest = months[months.length - 1]
    const span = timeframe === '3m' ? 3 : timeframe === '6m' ? 6 : 12
    const startMonth = shiftMonthKey(latest, -(span - 1))
    return transactions.filter((tx) => {
      const m = tx.date.slice(0, 7)
      return MONTH_KEY_RE.test(m) && m >= startMonth && m <= latest
    })
  }

  if (MONTH_KEY_RE.test(timeframe)) {
    return transactions.filter((tx) => tx.date.slice(0, 7) === timeframe)
  }

  return []
}

/**
 * Computes income, expenses, net savings, and savings rate in integer paise.
 * Reuses `summarizeTransactions()` per month so Dashboard and Analytics totals stay identical.
 */
export function computeFinancialOverview(transactions: MockTransaction[]): FinancialOverview {
  const months = getAvailableMonths(transactions)
  let incomePaise = 0
  let expensesPaise = 0

  for (const monthKey of months) {
    const summary = summarizeTransactions(transactions, monthKey)
    incomePaise += Math.round(summary.income * 100)
    expensesPaise += Math.round(summary.expenses * 100)
  }

  const savingsPaise = incomePaise - expensesPaise
  const savingsRate = incomePaise > 0 ? (savingsPaise / incomePaise) * 100 : null
  const transactionCount = transactions.filter((tx) => {
    const c = resolveTransactionClassification(tx)
    return c === 'INCOME' || c === 'EXPENSE'
  }).length

  return {
    income: incomePaise / 100,
    expenses: expensesPaise / 100,
    savings: savingsPaise / 100,
    savingsRate,
    transactionCount,
  }
}

/**
 * Aggregates debit transactions by category in integer paise, sorted descending by spend.
 * Credits/refunds are excluded from expense totals.
 */
export function computeCategoryExpenses(transactions: MockTransaction[]): CategoryExpense[] {
  const paiseByCategory = new Map<string, number>()
  const countByCategory = new Map<string, number>()
  let totalPaise = 0

  for (const tx of transactions) {
    if (resolveTransactionClassification(tx) !== 'EXPENSE' || !tx.category) continue
    const paise = Math.round(tx.amount * 100)
    totalPaise += paise
    paiseByCategory.set(tx.category, (paiseByCategory.get(tx.category) ?? 0) + paise)
    countByCategory.set(tx.category, (countByCategory.get(tx.category) ?? 0) + 1)
  }

  if (totalPaise === 0) return []

  return Array.from(paiseByCategory.entries())
    .map(([category, paise]) => ({
      category,
      amount: paise / 100,
      percent: (paise / totalPaise) * 100,
      transactionCount: countByCategory.get(category) ?? 0,
    }))
    .sort((a, b) => b.amount - a.amount || a.category.localeCompare(b.category))
}

/**
 * Builds a chronological monthly income vs. expenses series, reusing `summarizeTransactions()`.
 */
export function computeMonthlyComparison(
  transactions: MockTransaction[],
): MonthlyComparisonPoint[] {
  const months = getAvailableMonths(transactions)
  return months.map((monthKey) => {
    const summary = summarizeTransactions(transactions, monthKey)
    return {
      monthKey,
      label: formatMonthShortLabel(monthKey),
      income: summary.income,
      expenses: summary.expenses,
      savings: summary.savings,
    }
  })
}

/**
 * Computes debit spending trend with adaptive granularity:
 * - `'daily'` for single-month selections, `'3m'`, or datasets spanning <= 2 months
 * - `'monthly'` for longer multi-month ranges (`'6m'`, `'12m'`, `'all'` with > 2 months)
 */
export function computeSpendingTrend(
  transactions: MockTransaction[],
  timeframe: AnalyticsTimeframe = 'all',
): SpendingTrend {
  const months = getAvailableMonths(transactions)
  const useDaily =
    MONTH_KEY_RE.test(timeframe) || timeframe === '3m' || months.length <= 2

  const granularity: TrendGranularity = useDaily ? 'daily' : 'monthly'
  const paiseByKey = new Map<string, number>()
  const countByKey = new Map<string, number>()

  for (const tx of transactions) {
    if (resolveTransactionClassification(tx) !== 'EXPENSE') continue
    const key = useDaily ? tx.date : tx.date.slice(0, 7)
    if (!key) continue
    const paise = Math.round(tx.amount * 100)
    paiseByKey.set(key, (paiseByKey.get(key) ?? 0) + paise)
    countByKey.set(key, (countByKey.get(key) ?? 0) + 1)
  }

  const points: SpendingTrendPoint[] = Array.from(paiseByKey.entries())
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([key, paise]) => ({
      key,
      label: useDaily ? formatShortDate(key) : formatMonthShortLabel(key),
      expenses: paise / 100,
      transactionCount: countByKey.get(key) ?? 0,
    }))

  return { granularity, points }
}

/** Computes deterministic financial insights from actual transactions. */
export function computeAnalyticsInsights(transactions: MockTransaction[]): AnalyticsInsights {
  const categories = computeCategoryExpenses(transactions)
  const topCategory =
    categories.length > 0
      ? {
          category: categories[0].category,
          amount: categories[0].amount,
          percent: categories[0].percent,
        }
      : null

  let largestExpense: AnalyticsInsights['largestExpense'] = null
  let totalDebitPaise = 0
  const activeDays = new Set<string>()

  for (const tx of transactions) {
    if (resolveTransactionClassification(tx) !== 'EXPENSE' || !tx.category) continue
    const paise = Math.round(tx.amount * 100)
    totalDebitPaise += paise
    activeDays.add(tx.date)
    if (!largestExpense || tx.amount > largestExpense.amount) {
      largestExpense = {
        merchant: tx.merchant,
        category: tx.category,
        date: tx.date,
        amount: tx.amount,
      }
    }
  }

  const activeSpendingDays = activeDays.size
  const averageDailySpend =
    activeSpendingDays > 0 ? Math.round(totalDebitPaise / activeSpendingDays) / 100 : 0

  const monthly = computeMonthlyComparison(transactions)
  let monthOverMonth: AnalyticsInsights['monthOverMonth'] = null
  if (monthly.length >= 2) {
    const prev = monthly[monthly.length - 2]
    const curr = monthly[monthly.length - 1]
    const prevPaise = Math.round(prev.expenses * 100)
    const currPaise = Math.round(curr.expenses * 100)
    const deltaPaise = currPaise - prevPaise
    const deltaPercent = prevPaise > 0 ? (deltaPaise / prevPaise) * 100 : null
    monthOverMonth = {
      currentMonth: curr.label,
      previousMonth: prev.label,
      currentExpenses: curr.expenses,
      previousExpenses: prev.expenses,
      deltaAmount: deltaPaise / 100,
      deltaPercent,
    }
  }

  return {
    topCategory,
    largestExpense,
    averageDailySpend,
    activeSpendingDays,
    monthOverMonth,
  }
}
