import { expect, test } from '@playwright/test'
import { ApiError } from '../src/lib/api/client'
import { transactionsApi } from '../src/lib/api/transactionsApi'

test.describe('Stage 11C Transactions API contracts', () => {
  test('listAll loops through all pages without truncating results', async () => {
    const originalFetch = globalThis.fetch
    const calls: string[] = []

    globalThis.fetch = (async (input: RequestInfo | URL) => {
      const url = String(input)
      calls.push(url)

      if (url.includes('page=0')) {
        return new Response(
          JSON.stringify({
            items: [
              {
                id: 'tx-1',
                classification: 'EXPENSE',
                legacyType: 'debit',
                amountPaise: 10000,
                merchant: 'Cafe',
                txDate: '2026-12-10',
                categoryId: 'cat-1',
                accountId: 'acc-1',
                fromAccountId: null,
                toAccountId: null,
                description: null,
                createdAt: '2026-12-10T00:00:00Z',
                updatedAt: '2026-12-10T00:00:00Z',
              },
            ],
            page: 0,
            size: 100,
            totalElements: 2,
            totalPages: 2,
            hasNext: true,
            hasPrevious: false,
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        )
      }

      return new Response(
        JSON.stringify({
          items: [
            {
              id: 'tx-2',
              classification: 'TRANSFER',
              legacyType: 'debit',
              amountPaise: 50000,
              merchant: 'Transfer: Bank → Cash',
              txDate: '2026-12-09',
              categoryId: null,
              accountId: null,
              fromAccountId: 'acc-1',
              toAccountId: 'acc-2',
              description: null,
              createdAt: '2026-12-09T00:00:00Z',
              updatedAt: '2026-12-09T00:00:00Z',
            },
          ],
          page: 1,
          size: 100,
          totalElements: 2,
          totalPages: 2,
          hasNext: false,
          hasPrevious: true,
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      )
    }) as typeof fetch

    try {
      const items = await transactionsApi.listAll()
      expect(items).toHaveLength(2)
      expect(items.map((i) => i.id)).toEqual(['tx-1', 'tx-2'])
      expect(calls).toEqual([
        '/api/v1/transactions?page=0&size=100&sort=txDate%2Cdesc',
        '/api/v1/transactions?page=1&size=100&sort=txDate%2Cdesc',
      ])
    } finally {
      globalThis.fetch = originalFetch
    }
  })

  test('create, update, delete and list filters send expected REST payloads and surface ProblemDetail', async () => {
    const originalFetch = globalThis.fetch
    const calls: Array<{ url: string; method: string }> = []

    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      calls.push({ url, method })

      if (method === 'DELETE') {
        return new Response(null, { status: 204 })
      }
      if (method === 'POST' && init?.body && String(init.body).includes('archived-cat')) {
        return new Response(
          JSON.stringify({
            title: 'Conflict',
            status: 409,
            detail: 'Archived categories cannot be assigned to transactions',
            code: 'category-archived',
          }),
          { status: 409, headers: { 'content-type': 'application/problem+json' } },
        )
      }
      if (method === 'GET') {
        return new Response(
          JSON.stringify({
            items: [],
            page: 0,
            size: 20,
            totalElements: 0,
            totalPages: 0,
            hasNext: false,
            hasPrevious: false,
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        )
      }
      return new Response(
        JSON.stringify({
          id: 'tx-99',
          classification: 'LOAN_RECEIVED',
          legacyType: 'credit',
          amountPaise: 250000,
          merchant: 'Friend',
          txDate: '2026-12-18',
          categoryId: null,
          accountId: 'acc-1',
          fromAccountId: null,
          toAccountId: null,
          description: null,
          createdAt: '2026-12-18T00:00:00Z',
          updatedAt: '2026-12-18T00:00:00Z',
        }),
        { status: method === 'POST' ? 201 : 200, headers: { 'content-type': 'application/json' } },
      )
    }) as typeof fetch

    try {
      await transactionsApi.list({
        classification: 'EXPENSE',
        accountId: 'acc-1',
        q: 'coffee',
        fromDate: '2026-12-01',
        toDate: '2026-12-31',
        page: 0,
        size: 20,
        sort: 'amountPaise,asc',
      })

      await transactionsApi.create({
        classification: 'LOAN_RECEIVED',
        legacyType: 'credit',
        amountPaise: 250000,
        merchant: 'Friend',
        txDate: '2026-12-18',
        accountId: 'acc-1',
      })

      await expect(
        transactionsApi.create({
          classification: 'EXPENSE',
          legacyType: 'debit',
          amountPaise: 1000,
          merchant: 'Old',
          txDate: '2026-12-18',
          categoryId: 'archived-cat',
          accountId: 'acc-1',
        }),
      ).rejects.toMatchObject({
        name: 'ApiError',
        status: 409,
        code: 'category-archived',
      } satisfies Partial<ApiError>)

      await transactionsApi.update('tx-99', {
        classification: 'LOAN_RECEIVED',
        legacyType: 'credit',
        amountPaise: 300000,
        merchant: 'Friend',
        txDate: '2026-12-18',
        accountId: 'acc-1',
      })

      await transactionsApi.delete('tx-99')

      expect(calls).toEqual([
        {
          url: '/api/v1/transactions?classification=EXPENSE&accountId=acc-1&fromDate=2026-12-01&toDate=2026-12-31&q=coffee&page=0&size=20&sort=amountPaise%2Casc',
          method: 'GET',
        },
        { url: '/api/v1/transactions', method: 'POST' },
        { url: '/api/v1/transactions', method: 'POST' },
        { url: '/api/v1/transactions/tx-99', method: 'PUT' },
        { url: '/api/v1/transactions/tx-99', method: 'DELETE' },
      ])
    } finally {
      globalThis.fetch = originalFetch
    }
  })
})
