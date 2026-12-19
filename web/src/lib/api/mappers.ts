import type { AccountWithBalance } from '../../features/accounts/types'
import type { BudgetProgress, BudgetSummary } from '../../features/budgets/types'
import type { Category } from '../../features/categories/types'
import type { MockTransaction } from '../../features/dashboard/mockData'
import type {
  AnalyticsInsights,
  CategoryExpense,
  FinancialOverview,
  MonthlyComparisonPoint,
  SpendingTrend,
} from '../analytics'
import { fromPaise } from './money'
import type {
  AccountResponseDto,
  AnalyticsInsightsResponseDto,
  BudgetProgressResponseDto,
  BudgetSummaryResponseDto,
  CategoryExpenseResponseDto,
  CategoryResponseDto,
  FinancialOverviewResponseDto,
  MonthlyComparisonResponseDto,
  SpendingTrendResponseDto,
  TransactionResponseDto,
} from './types'

export function mapAccountDto(dto: AccountResponseDto): AccountWithBalance {
  return {
    id: dto.id,
    name: dto.name,
    type: dto.type,
    openingBalance: fromPaise(dto.openingBalancePaise),
    balance: fromPaise(dto.balancePaise),
    transactionCount: dto.transactionCount,
    userTransactionCount: dto.transactionCount,
  }
}

export function mapCategoryDto(dto: CategoryResponseDto): Category {
  return {
    id: dto.id,
    name: dto.name,
    type: dto.type,
    isBuiltIn: dto.isBuiltIn,
    isArchived: dto.isArchived,
    iconKey: dto.iconKey,
    accentClass: dto.accentClass,
    inUse: dto.inUse,
  }
}

export function mapTransactionDto(dto: TransactionResponseDto): MockTransaction {
  return {
    id: dto.id,
    merchant: dto.merchant,
    date: dto.txDate,
    type: dto.legacyType,
    classification: dto.classification,
    amount: fromPaise(dto.amountPaise),
    category: dto.categoryId ?? undefined,
    accountId: dto.accountId ?? undefined,
    fromAccountId: dto.fromAccountId ?? undefined,
    toAccountId: dto.toAccountId ?? undefined,
    description: dto.description ?? undefined,
  }
}

export function mapBudgetProgressDto(dto: BudgetProgressResponseDto): BudgetProgress {
  return {
    id: dto.id,
    month: dto.month,
    category: dto.categoryId,
    limit: fromPaise(dto.limitPaise),
    spent: fromPaise(dto.spentPaise),
    remaining: fromPaise(dto.remainingPaise),
    percentUsed: dto.percentUsed,
    status: dto.status,
    transactionCount: dto.transactionCount,
  }
}

export function mapBudgetSummaryDto(dto: BudgetSummaryResponseDto): BudgetSummary {
  return {
    totalLimit: fromPaise(dto.totalLimitPaise),
    totalSpent: fromPaise(dto.totalSpentPaise),
    totalRemaining: fromPaise(dto.totalRemainingPaise),
    percentUsed: dto.percentUsed,
    warningCount: dto.warningCount,
    exceededCount: dto.exceededCount,
  }
}

export function mapFinancialOverviewDto(dto: FinancialOverviewResponseDto): FinancialOverview {
  return {
    income: fromPaise(dto.incomePaise),
    expenses: fromPaise(dto.expensesPaise),
    savings: fromPaise(dto.savingsPaise),
    savingsRate: dto.savingsRate,
    transactionCount: dto.transactionCount,
  }
}

export function mapCategoryExpenseDto(dto: CategoryExpenseResponseDto): CategoryExpense {
  return {
    category: dto.categoryName,
    amount: fromPaise(dto.amountPaise),
    percent: dto.percent,
    transactionCount: dto.transactionCount,
  }
}

export function mapMonthlyComparisonDto(dto: MonthlyComparisonResponseDto): MonthlyComparisonPoint {
  return {
    monthKey: dto.monthKey,
    label: dto.label,
    income: fromPaise(dto.incomePaise),
    expenses: fromPaise(dto.expensesPaise),
    savings: fromPaise(dto.savingsPaise),
  }
}

export function mapSpendingTrendDto(dto: SpendingTrendResponseDto): SpendingTrend {
  return {
    granularity: dto.granularity,
    points: dto.points.map((p) => ({
      key: p.key,
      label: p.label,
      expenses: fromPaise(p.expensesPaise),
      transactionCount: p.transactionCount,
    })),
  }
}

export function mapAnalyticsInsightsDto(dto: AnalyticsInsightsResponseDto): AnalyticsInsights {
  return {
    topCategory: dto.topCategory
      ? {
          category: dto.topCategory.categoryName,
          amount: fromPaise(dto.topCategory.amountPaise),
          percent: dto.topCategory.percent,
        }
      : null,
    largestExpense: dto.largestExpense
      ? {
          merchant: dto.largestExpense.merchant,
          category: dto.largestExpense.categoryName,
          date: dto.largestExpense.txDate,
          amount: fromPaise(dto.largestExpense.amountPaise),
        }
      : null,
    averageDailySpend: fromPaise(dto.averageDailySpendPaise),
    activeSpendingDays: dto.activeSpendingDays,
    monthOverMonth: dto.monthOverMonth
      ? {
          currentMonth: dto.monthOverMonth.currentMonth,
          previousMonth: dto.monthOverMonth.previousMonth,
          currentExpenses: fromPaise(dto.monthOverMonth.currentExpensesPaise),
          previousExpenses: fromPaise(dto.monthOverMonth.previousExpensesPaise),
          deltaAmount: fromPaise(dto.monthOverMonth.deltaAmountPaise),
          deltaPercent: dto.monthOverMonth.deltaPercent,
        }
      : null,
  }
}
