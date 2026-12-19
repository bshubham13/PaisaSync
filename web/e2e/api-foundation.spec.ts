import { expect, test } from '@playwright/test'
import { buildQueryString, parseProblemDetail } from '../src/lib/api/client'
import {
  mapAccountDto,
  mapAnalyticsInsightsDto,
  mapBudgetProgressDto,
  mapBudgetSummaryDto,
  mapCategoryDto,
  mapCategoryExpenseDto,
  mapFinancialOverviewDto,
  mapMonthlyComparisonDto,
  mapSpendingTrendDto,
  mapTransactionDto,
} from '../src/lib/api/mappers'
import { fromPaise, toPaise } from '../src/lib/api/money'

test.describe('Stage 11A API foundation', () => {
  test('toPaise and fromPaise convert safely and reject invalid numbers', () => {
    expect(toPaise(0)).toBe(0)
    expect(toPaise(19.99)).toBe(1999)
    expect(toPaise(125000.5)).toBe(12500050)
    expect(toPaise(-486.25)).toBe(-48625)
    expect(fromPaise(0)).toBe(0)
    expect(fromPaise(1999)).toBe(19.99)
    expect(fromPaise(-48625)).toBe(-486.25)

    expect(() => toPaise(Number.NaN)).toThrow(RangeError)
    expect(() => toPaise(Number.POSITIVE_INFINITY)).toThrow(RangeError)
    expect(() => fromPaise(Number.MAX_SAFE_INTEGER + 1)).toThrow(RangeError)
  })

  test('parseProblemDetail maps RFC 7807 payloads and fallbacks to ApiError', () => {
    const err = parseProblemDetail(400, {
      type: 'https://paisasync.local/errors/validation-failed',
      title: 'Validation Failed',
      status: 400,
      detail: 'Request validation failed',
      code: 'validation-failed',
      errors: { name: 'Account name is required' },
    })

    expect(err.name).toBe('ApiError')
    expect(err.status).toBe(400)
    expect(err.title).toBe('Validation Failed')
    expect(err.message).toBe('Request validation failed')
    expect(err.code).toBe('validation-failed')
    expect(err.fieldErrors).toEqual({ name: 'Account name is required' })

    const fallback = parseProblemDetail(502, null, 'Bad Gateway')
    expect(fallback.status).toBe(502)
    expect(fallback.message).toBe('Bad Gateway')
    expect(fallback.code).toBe('request-failed')
  })

  test('buildQueryString omits empty values and encodes parameters', () => {
    expect(
      buildQueryString({
        classification: 'EXPENSE',
        q: '100% organic',
        accountId: undefined,
        categoryId: null,
        fromDate: '',
        page: 0,
        includeArchived: false,
      }),
    ).toBe('?classification=EXPENSE&q=100%25+organic&page=0&includeArchived=false')
    expect(buildQueryString({})).toBe('')
  })

  test('mappers convert backend DTOs and paise values accurately', () => {
    const account = mapAccountDto({
      id: 'acc-1',
      name: 'HDFC Bank',
      type: 'bank',
      openingBalancePaise: 100000,
      balancePaise: 125050,
      transactionCount: 3,
      createdAt: '2026-12-01T00:00:00Z',
      updatedAt: '2026-12-02T00:00:00Z',
    })
    expect(account.openingBalance).toBe(1000)
    expect(account.balance).toBe(1250.5)
    expect(account.userTransactionCount).toBe(3)

    const category = mapCategoryDto({
      id: 'cat-1',
      code: 'food_dining',
      name: 'Food & Dining',
      type: 'expense',
      isBuiltIn: true,
      isArchived: false,
      iconKey: 'utensils',
      accentClass: 'bg-accent/10 text-accent',
      inUse: true,
    })
    expect(category.id).toBe('cat-1')
    expect(category.iconKey).toBe('utensils')

    const tx = mapTransactionDto({
      id: 'tx-1',
      classification: 'TRANSFER',
      legacyType: 'debit',
      amountPaise: 25075,
      merchant: 'Transfer: HDFC → Cash',
      txDate: '2026-12-10',
      categoryId: null,
      accountId: null,
      fromAccountId: 'acc-1',
      toAccountId: 'acc-2',
      description: null,
      createdAt: '2026-12-10T00:00:00Z',
      updatedAt: '2026-12-10T00:00:00Z',
    })
    expect(tx.amount).toBe(250.75)
    expect(tx.category).toBeUndefined()
    expect(tx.description).toBeUndefined()
    expect(tx.fromAccountId).toBe('acc-1')
    expect(tx.toAccountId).toBe('acc-2')

    const budget = mapBudgetProgressDto({
      id: 'b-1',
      month: '2026-12',
      categoryId: 'cat-1',
      limitPaise: 500000,
      spentPaise: 400000,
      remainingPaise: 100000,
      percentUsed: 80,
      status: 'warning',
      transactionCount: 2,
      createdAt: '2026-12-01T00:00:00Z',
      updatedAt: '2026-12-05T00:00:00Z',
    })
    expect(budget.limit).toBe(5000)
    expect(budget.spent).toBe(4000)
    expect(budget.remaining).toBe(1000)

    const summary = mapBudgetSummaryDto({
      totalLimitPaise: 500000,
      totalSpentPaise: 400000,
      totalRemainingPaise: 100000,
      percentUsed: 80,
      warningCount: 1,
      exceededCount: 0,
    })
    expect(summary.totalRemaining).toBe(1000)

    const overview = mapFinancialOverviewDto({
      incomePaise: 0,
      expensesPaise: 50000,
      savingsPaise: -50000,
      savingsRate: null,
      transactionCount: 1,
    })
    expect(overview.savingsRate).toBeNull()
    expect(overview.savings).toBe(-500)

    expect(
      mapCategoryExpenseDto({
        categoryId: 'cat-1',
        categoryName: 'Food & Dining',
        amountPaise: 50000,
        percent: 100,
        transactionCount: 1,
      }).amount,
    ).toBe(500)

    expect(
      mapMonthlyComparisonDto({
        monthKey: '2026-12',
        label: 'Dec 2026',
        incomePaise: 100000,
        expensesPaise: 50000,
        savingsPaise: 50000,
      }).savings,
    ).toBe(500)

    expect(
      mapSpendingTrendDto({
        granularity: 'daily',
        points: [{ key: '2026-12-01', label: '1 Dec', expensesPaise: 2500, transactionCount: 1 }],
      }).points[0].expenses,
    ).toBe(25)

    const insights = mapAnalyticsInsightsDto({
      topCategory: null,
      largestExpense: null,
      averageDailySpendPaise: 0,
      activeSpendingDays: 0,
      monthOverMonth: null,
    })
    expect(insights.topCategory).toBeNull()
    expect(insights.monthOverMonth).toBeNull()
  })
})
