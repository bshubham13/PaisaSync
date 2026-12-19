import { expect, test } from '@playwright/test'
import { analyticsApi } from '../src/lib/api/analyticsApi'
import { budgetsApi } from '../src/lib/api/budgetsApi'
import { ApiError } from '../src/lib/api/client'

test.describe('Stage 11D Budgets & Analytics API contracts', () => {
  test('budgetsApi handles CRUD, month filter, and 409 conflicts', async () => {
    const originalFetch = globalThis.fetch
    const calls: Array<{ url: string; method: string }> = []

    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      calls.push({ url, method })

      if (method === 'DELETE') {
        return new Response(null, { status: 204 })
      }
      if (method === 'POST' && init?.body && String(init.body).includes('dup-cat')) {
        return new Response(
          JSON.stringify({
            title: 'Conflict',
            status: 409,
            detail: 'A budget for this category and month already exists',
            code: 'budget-already-exists',
          }),
          { status: 409, headers: { 'content-type': 'application/problem+json' } },
        )
      }
      if (method === 'GET') {
        return new Response(
          JSON.stringify({
            items: [
              {
                id: 'b-1',
                month: '2026-12',
                categoryId: 'cat-food',
                limitPaise: 500000,
                spentPaise: 400000,
                remainingPaise: 100000,
                percentUsed: 80,
                status: 'warning',
                transactionCount: 2,
                createdAt: '2026-12-01T00:00:00Z',
                updatedAt: '2026-12-05T00:00:00Z',
              },
            ],
            summary: {
              totalLimitPaise: 500000,
              totalSpentPaise: 400000,
              totalRemainingPaise: 100000,
              percentUsed: 80,
              warningCount: 1,
              exceededCount: 0,
            },
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        )
      }
      return new Response(
        JSON.stringify({
          id: 'b-1',
          month: '2026-12',
          categoryId: 'cat-food',
          limitPaise: 600000,
          spentPaise: 400000,
          remainingPaise: 200000,
          percentUsed: 66.67,
          status: 'on_track',
          transactionCount: 2,
          createdAt: '2026-12-01T00:00:00Z',
          updatedAt: '2026-12-06T00:00:00Z',
        }),
        { status: method === 'POST' ? 201 : 200, headers: { 'content-type': 'application/json' } },
      )
    }) as typeof fetch

    try {
      const list = await budgetsApi.list('2026-12')
      expect(list.items[0].status).toBe('warning')
      expect(list.summary.warningCount).toBe(1)

      await expect(
        budgetsApi.create({ month: '2026-12', categoryId: 'dup-cat', limitPaise: 100000 }),
      ).rejects.toMatchObject({
        name: 'ApiError',
        status: 409,
        code: 'budget-already-exists',
      } satisfies Partial<ApiError>)

      const updated = await budgetsApi.update('b-1', {
        month: '2026-12',
        categoryId: 'cat-food',
        limitPaise: 600000,
      })
      expect(updated.status).toBe('on_track')

      await budgetsApi.delete('b-1')

      expect(calls).toEqual([
        { url: '/api/v1/budgets?month=2026-12', method: 'GET' },
        { url: '/api/v1/budgets', method: 'POST' },
        { url: '/api/v1/budgets/b-1', method: 'PUT' },
        { url: '/api/v1/budgets/b-1', method: 'DELETE' },
      ])
    } finally {
      globalThis.fetch = originalFetch
    }
  })

  test('analyticsApi calls all six endpoints with timeframe and surfaces 400 errors', async () => {
    const originalFetch = globalThis.fetch
    const calls: string[] = []

    globalThis.fetch = (async (input: RequestInfo | URL) => {
      const url = String(input)
      calls.push(url)

      if (url.includes('timeframe=bad')) {
        return new Response(
          JSON.stringify({
            title: 'Bad Request',
            status: 400,
            detail: 'Invalid timeframe',
            code: 'invalid-parameter',
          }),
          { status: 400, headers: { 'content-type': 'application/problem+json' } },
        )
      }
      if (url.endsWith('/months')) {
        return new Response(JSON.stringify(['2026-11', '2026-12']), {
          status: 200,
          headers: { 'content-type': 'application/json' },
        })
      }
      return new Response(
        JSON.stringify(
          url.includes('/categories') || url.includes('/monthly')
            ? []
            : url.includes('/trend')
              ? { granularity: 'daily', points: [] }
              : url.includes('/insights')
                ? {
                    topCategory: null,
                    largestExpense: null,
                    averageDailySpendPaise: 0,
                    activeSpendingDays: 0,
                    monthOverMonth: null,
                  }
                : {
                    incomePaise: 100000,
                    expensesPaise: 40000,
                    savingsPaise: 60000,
                    savingsRate: 60,
                    transactionCount: 2,
                  },
        ),
        { status: 200, headers: { 'content-type': 'application/json' } },
      )
    }) as typeof fetch

    try {
      expect(await analyticsApi.months()).toEqual(['2026-11', '2026-12'])
      expect((await analyticsApi.overview('3m')).savingsRate).toBe(60)
      await analyticsApi.categories('3m')
      await analyticsApi.monthly('3m')
      expect((await analyticsApi.trend('3m')).granularity).toBe('daily')
      await analyticsApi.insights('3m')

      await expect(analyticsApi.overview('bad')).rejects.toMatchObject({
        name: 'ApiError',
        status: 400,
        code: 'invalid-parameter',
      } satisfies Partial<ApiError>)

      expect(calls).toEqual([
        '/api/v1/analytics/months',
        '/api/v1/analytics/overview?timeframe=3m',
        '/api/v1/analytics/categories?timeframe=3m',
        '/api/v1/analytics/monthly?timeframe=3m',
        '/api/v1/analytics/trend?timeframe=3m',
        '/api/v1/analytics/insights?timeframe=3m',
        '/api/v1/analytics/overview?timeframe=bad',
      ])
    } finally {
      globalThis.fetch = originalFetch
    }
  })
})
