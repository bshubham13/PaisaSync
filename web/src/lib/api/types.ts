import type { AccountType } from '../../features/accounts/types'
import type { BudgetStatus } from '../../features/budgets/types'
import type { CategoryIconKey, CategoryType } from '../../features/categories/types'
import type { TransactionClassification, TransactionType } from '../../features/dashboard/mockData'

// ---- Accounts ----
export interface AccountRequestDto {
  name: string
  type: AccountType
  openingBalancePaise: number
}

export interface AccountResponseDto {
  id: string
  name: string
  type: AccountType
  openingBalancePaise: number
  balancePaise: number
  transactionCount: number
  createdAt: string
  updatedAt: string
}

// ---- Categories ----
export interface CreateCategoryRequestDto {
  name: string
  type: CategoryType
  iconKey?: CategoryIconKey | null
  accentClass?: string | null
}

export interface RenameCategoryRequestDto {
  name: string
}

export interface CategoryResponseDto {
  id: string
  code: string | null
  name: string
  type: CategoryType
  isBuiltIn: boolean
  isArchived: boolean
  iconKey: CategoryIconKey
  accentClass: string
  inUse: boolean
}

// ---- Transactions ----
export interface TransactionRequestDto {
  classification?: TransactionClassification | null
  legacyType?: TransactionType | null
  amountPaise: number
  merchant?: string | null
  txDate: string
  categoryId?: string | null
  accountId?: string | null
  fromAccountId?: string | null
  toAccountId?: string | null
  description?: string | null
}

export interface TransactionResponseDto {
  id: string
  classification: TransactionClassification
  legacyType: TransactionType
  amountPaise: number
  merchant: string
  txDate: string
  categoryId: string | null
  accountId: string | null
  fromAccountId: string | null
  toAccountId: string | null
  description: string | null
  createdAt: string
  updatedAt: string
}

export interface PagedTransactionResponseDto {
  items: TransactionResponseDto[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  hasPrevious: boolean
}

export interface TransactionListParams {
  classification?: TransactionClassification
  accountId?: string
  categoryId?: string
  fromDate?: string
  toDate?: string
  q?: string
  page?: number
  size?: number
  sort?: string
}

// ---- Budgets ----
export interface BudgetRequestDto {
  month: string
  categoryId: string
  limitPaise: number
}

export interface BudgetProgressResponseDto {
  id: string
  month: string
  categoryId: string
  limitPaise: number
  spentPaise: number
  remainingPaise: number
  percentUsed: number
  status: BudgetStatus
  transactionCount: number
  createdAt: string
  updatedAt: string
}

export interface BudgetSummaryResponseDto {
  totalLimitPaise: number
  totalSpentPaise: number
  totalRemainingPaise: number
  percentUsed: number
  warningCount: number
  exceededCount: number
}

export interface BudgetListResponseDto {
  items: BudgetProgressResponseDto[]
  summary: BudgetSummaryResponseDto
}

// ---- Analytics ----
export type TrendGranularityDto = 'daily' | 'monthly'

export interface FinancialOverviewResponseDto {
  incomePaise: number
  expensesPaise: number
  savingsPaise: number
  savingsRate: number | null
  transactionCount: number
}

export interface CategoryExpenseResponseDto {
  categoryId: string
  categoryName: string
  amountPaise: number
  percent: number
  transactionCount: number
}

export interface MonthlyComparisonResponseDto {
  monthKey: string
  label: string
  incomePaise: number
  expensesPaise: number
  savingsPaise: number
}

export interface SpendingTrendPointResponseDto {
  key: string
  label: string
  expensesPaise: number
  transactionCount: number
}

export interface SpendingTrendResponseDto {
  granularity: TrendGranularityDto
  points: SpendingTrendPointResponseDto[]
}

export interface AnalyticsInsightsResponseDto {
  topCategory: {
    categoryId: string
    categoryName: string
    amountPaise: number
    percent: number
  } | null
  largestExpense: {
    merchant: string
    categoryId: string
    categoryName: string
    txDate: string
    amountPaise: number
  } | null
  averageDailySpendPaise: number
  activeSpendingDays: number
  monthOverMonth: {
    currentMonth: string
    previousMonth: string
    currentExpensesPaise: number
    previousExpensesPaise: number
    deltaAmountPaise: number
    deltaPercent: number | null
  } | null
}
