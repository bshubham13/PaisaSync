/**
 * PaisaSync — mock dashboard data.
 *
 * CLEARLY FICTIONAL demo figures for presentation only. No backend exists;
 * everything here is hand-authored placeholder data. Replace when the API
 * integration phase arrives.
 */

export interface MonthBalance {
  /** Stable key, e.g. "2026-11". */
  key: string
  /** Display month name, e.g. "November". */
  month: string
  year: number
  /** Total net balance across accounts, in INR. */
  totalBalance: number
  /** Income in the period, INR. */
  income: number
  /** Expenses in the period, INR. */
  expenses: number
  /** Savings (income − expenses), INR. */
  savings: number
  /** Trends vs the previous month, in percent points (e.g. 2.1 = +2.1%). */
  trends: {
    balance: number
    income: number
    expenses: number
    savings: number
  }
  /** Weekly mini-series for the period sparklines (sums approx. the totals). */
  spark: {
    income: number[]
    expenses: number[]
    savings: number[]
  }
  /** Cash-flow day-series used by the Cash Flow chart (income vs expenses). */
  cashFlow: { day: string; income: number; expenses: number }[]
  /** Expense distribution by category for the current month. */
  categories: { name: string; value: number }[]
}

const CURRENT = '2026-11'

export const MONTHS: MonthBalance[] = [
  {
    key: '2026-09',
    month: 'September',
    year: 2026,
    totalBalance: 412000,
    income: 118000,
    expenses: 88200,
    savings: 29800,
    trends: { balance: -0.4, income: 1.2, expenses: 3.1, savings: -4.2 },
    spark: {
      income: [23000, 24000, 22000, 25000, 24000],
      expenses: [18500, 17600, 17000, 17400, 17700],
      savings: [4500, 6400, 5000, 7600, 6300],
    },
    cashFlow: [
      { day: 'W1', income: 23600, expenses: 17600 },
      { day: 'W2', income: 23600, expenses: 17600 },
      { day: 'W3', income: 23600, expenses: 17700 },
      { day: 'W4', income: 23600, expenses: 17600 },
      { day: 'W5', income: 23600, expenses: 17700 },
    ],
    categories: [
      { name: 'Rent & Housing', value: 26000 },
      { name: 'Food & Dining', value: 17000 },
      { name: 'Shopping', value: 13000 },
      { name: 'Transport', value: 9200 },
      { name: 'Health', value: 7000 },
      { name: 'Entertainment', value: 6500 },
      { name: 'Other', value: 9500 },
    ],
  },
  {
    key: '2026-10',
    month: 'October',
    year: 2026,
    totalBalance: 436250,
    income: 126400,
    expenses: 90600,
    savings: 35800,
    trends: { balance: 1.3, income: 7.1, expenses: 2.7, savings: 20.1 },
    spark: {
      income: [24500, 26000, 25000, 25400, 25500],
      expenses: [18000, 18500, 17700, 18300, 18100],
      savings: [6500, 7500, 7300, 7100, 7400],
    },
    cashFlow: [
      { day: 'W1', income: 25300, expenses: 18100 },
      { day: 'W2', income: 25200, expenses: 18100 },
      { day: 'W3', income: 25300, expenses: 18100 },
      { day: 'W4', income: 25200, expenses: 18200 },
      { day: 'W5', income: 25400, expenses: 18100 },
    ],
    categories: [
      { name: 'Rent & Housing', value: 27500 },
      { name: 'Food & Dining', value: 18000 },
      { name: 'Shopping', value: 13500 },
      { name: 'Transport', value: 9500 },
      { name: 'Health', value: 7500 },
      { name: 'Entertainment', value: 6800 },
      { name: 'Other', value: 7800 },
    ],
  },
  {
    key: '2026-11',
    month: 'November',
    year: 2026,
    totalBalance: 482350,
    income: 138500,
    expenses: 92400,
    savings: 46100,
    trends: { balance: 2.1, income: 9.6, expenses: 2.0, savings: 28.8 },
    spark: {
      income: [28000, 30000, 24500, 26500, 29500],
      expenses: [18000, 19500, 17500, 18500, 18900],
      savings: [10000, 10500, 7000, 8000, 10600],
    },
    cashFlow: [
      { day: 'W1', income: 27700, expenses: 18500 },
      { day: 'W2', income: 27800, expenses: 18500 },
      { day: 'W3', income: 27700, expenses: 18400 },
      { day: 'W4', income: 27600, expenses: 18500 },
      { day: 'W5', income: 27700, expenses: 18500 },
    ],
    categories: [
      { name: 'Rent & Housing', value: 28000 },
      { name: 'Food & Dining', value: 18500 },
      { name: 'Shopping', value: 14200 },
      { name: 'Transport', value: 9800 },
      { name: 'Health', value: 7600 },
      { name: 'Entertainment', value: 6900 },
      { name: 'Other', value: 7400 },
    ],
  },
]

/* ---------------------------------------------------------
   Phase 2C — Recent transactions & accounts overview (mock)
   --------------------------------------------------------- */

export type TransactionType = 'credit' | 'debit'

export type TransactionClassification = 'EXPENSE' | 'INCOME' | 'TRANSFER' | 'LOAN_RECEIVED'

export interface MockTransaction {
  id: string
  merchant: string
  /** Stable category ID; required for EXPENSE and INCOME, omitted for TRANSFER and LOAN_RECEIVED. */
  category?: string
  /** ISO date, e.g. "2026-11-28". */
  date: string
  /** Account-level direction for legacy compatibility. */
  type: TransactionType
  /** Financial classification; defaults to EXPENSE (debit) or INCOME (credit) for legacy records. */
  classification?: TransactionClassification
  /** Absolute amount in INR (sign is implied by `type`/`classification`). */
  amount: number
  /**
   * Optional free-text note / raw description (bank SMS or CSV text). Kept out
   * of `merchant` so the search can target it independently; not used by the
   * dashboard's recent list. Metadata intended for a future backend.
   */
  description?: string
  /** Linked account for EXPENSE, INCOME, and LOAN_RECEIVED. */
  accountId?: string
  /** Source account for TRANSFER. */
  fromAccountId?: string
  /** Destination account for TRANSFER. */
  toAccountId?: string
}

/** Resolves effective transaction classification, defaulting legacy records by direction. */
export function resolveTransactionClassification(
  tx: Pick<MockTransaction, 'type' | 'classification'>,
): TransactionClassification {
  if (tx.classification) return tx.classification
  return tx.type === 'credit' ? 'INCOME' : 'EXPENSE'
}

/** The dashboard's 5 most recent transactions, newest first. Fictional. */
export const RECENT_TRANSACTIONS: MockTransaction[] = [
  { id: 't-5', merchant: 'Zomato', category: 'Food & Dining', date: '2026-11-28', type: 'debit', amount: 486 },
  { id: 't-4', merchant: 'Myntra', category: 'Shopping', date: '2026-11-27', type: 'debit', amount: 1920 },
  { id: 't-3', merchant: 'Uber', category: 'Transport', date: '2026-11-26', type: 'debit', amount: 312 },
  { id: 't-2', merchant: 'Apollo Pharmacy', category: 'Health', date: '2026-11-25', type: 'debit', amount: 748 },
  { id: 't-1', merchant: 'Amazon Refund', category: 'Shopping', date: '2026-11-24', type: 'credit', amount: 1100 },
]

export type AccountType = 'bank' | 'savings' | 'wallet' | 'cash'

export interface MockAccount {
  id: string
  name: string
  type: AccountType
  /** Current balance in INR. */
  balance: number
}

/** Accounts backing the total balance. Balances reconcile with the current
 *  month's `totalBalance` (482350) and the hero's "6 accounts · no debts". */
export const ACCOUNTS: MockAccount[] = [
  { id: 'a-1', name: 'Salary Account', type: 'bank', balance: 138500 },
  { id: 'a-2', name: 'Everyday Checking', type: 'bank', balance: 109300 },
  { id: 'a-3', name: 'High-Yield Saver', type: 'savings', balance: 162000 },
  { id: 'a-4', name: 'Emergency Fund', type: 'savings', balance: 52000 },
  { id: 'a-5', name: 'Digital Wallet', type: 'wallet', balance: 12550 },
  { id: 'a-6', name: 'Cash on Hand', type: 'cash', balance: 8000 },
]

/** Index of the current month within MONTHS. */
export const CURRENT_MONTH_INDEX = MONTHS.findIndex((m) => m.key === CURRENT)

export function isCurrentMonth(month: MonthBalance): boolean {
  return month.key === CURRENT
}

/**
 * Aggregate the live transaction ledger for a month key ("YYYY-MM").
 * Sums in integer paise internally so decimal amounts accumulate with no
 * floating-point drift; returns INR rupees with exact 2-decimal fidelity.
 * A month with no transactions yields { income: 0, expenses: 0, savings: 0 }.
 */
export function summarizeTransactions(
  transactions: MockTransaction[],
  monthKey: string,
): { income: number; expenses: number; savings: number } {
  let incomePaise = 0
  let expensesPaise = 0
  for (const t of transactions) {
    if (t.date.slice(0, 7) !== monthKey) continue
    const classification = resolveTransactionClassification(t)
    const paise = Math.round(t.amount * 100)
    if (classification === 'INCOME') incomePaise += paise
    else if (classification === 'EXPENSE') expensesPaise += paise
  }
  const income = incomePaise / 100
  const expenses = expensesPaise / 100
  return { income, expenses, savings: income - expenses }
}
