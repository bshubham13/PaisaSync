import { expect, test } from '@playwright/test'
import { accountsApi } from '../src/lib/api/accountsApi'
import { ApiError } from '../src/lib/api/client'
import { categoriesApi } from '../src/lib/api/categoriesApi'
import { mapCategoryDto } from '../src/lib/api/mappers'
import { isCategoryInUse } from '../src/lib/categoryLifecycle'

test.describe('Stage 11B Accounts & Categories API contracts', () => {
  test('accountsApi sends expected REST requests and surfaces 409/404 ProblemDetail', async () => {
    const originalFetch = globalThis.fetch
    const calls: Array<{ url: string; method: string; body?: string }> = []

    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      const body = typeof init?.body === 'string' ? init.body : undefined
      calls.push({ url, method, body })

      if (method === 'GET' && url === '/api/v1/accounts') {
        return new Response(
          JSON.stringify([
            {
              id: 'acc-1',
              name: 'HDFC Bank',
              type: 'bank',
              openingBalancePaise: 100000,
              balancePaise: 125000,
              transactionCount: 2,
              createdAt: '2026-12-01T00:00:00Z',
              updatedAt: '2026-12-01T00:00:00Z',
            },
          ]),
          { status: 200, headers: { 'content-type': 'application/json' } },
        )
      }
      if (method === 'POST' && url === '/api/v1/accounts') {
        return new Response(
          JSON.stringify({
            title: 'Conflict',
            status: 409,
            detail: 'An account with this name already exists',
            code: 'account-already-exists',
          }),
          { status: 409, headers: { 'content-type': 'application/problem+json' } },
        )
      }
      if (method === 'PUT') {
        return new Response(
          JSON.stringify({
            id: 'acc-1',
            name: 'HDFC Savings',
            type: 'savings',
            openingBalancePaise: 200000,
            balancePaise: 225000,
            transactionCount: 2,
            createdAt: '2026-12-01T00:00:00Z',
            updatedAt: '2026-12-02T00:00:00Z',
          }),
          { status: 200, headers: { 'content-type': 'application/json' } },
        )
      }
      if (method === 'DELETE') {
        return new Response(
          JSON.stringify({
            title: 'Conflict',
            status: 409,
            detail: 'Accounts with linked transactions cannot be deleted',
            code: 'account-in-use',
          }),
          { status: 409, headers: { 'content-type': 'application/problem+json' } },
        )
      }
      return new Response(null, { status: 404 })
    }) as typeof fetch

    try {
      const list = await accountsApi.list()
      expect(list[0].balancePaise).toBe(125000)

      await expect(
        accountsApi.create({ name: 'HDFC Bank', type: 'bank', openingBalancePaise: 0 }),
      ).rejects.toMatchObject({
        name: 'ApiError',
        status: 409,
        code: 'account-already-exists',
      } satisfies Partial<ApiError>)

      const updated = await accountsApi.update('acc-1', {
        name: 'HDFC Savings',
        type: 'savings',
        openingBalancePaise: 200000,
      })
      expect(updated.name).toBe('HDFC Savings')

      await expect(accountsApi.delete('acc-1')).rejects.toMatchObject({
        name: 'ApiError',
        status: 409,
        code: 'account-in-use',
      } satisfies Partial<ApiError>)

      expect(calls.map((c) => `${c.method} ${c.url}`)).toEqual([
        'GET /api/v1/accounts',
        'POST /api/v1/accounts',
        'PUT /api/v1/accounts/acc-1',
        'DELETE /api/v1/accounts/acc-1',
      ])
    } finally {
      globalThis.fetch = originalFetch
    }
  })

  test('categoriesApi handles includeArchived, rename, archive, restore, and delete', async () => {
    const originalFetch = globalThis.fetch
    const calls: Array<{ url: string; method: string; body?: string }> = []

    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      const body = typeof init?.body === 'string' ? init.body : undefined
      calls.push({ url, method, body })

      if (method === 'DELETE') {
        return new Response(null, { status: 204 })
      }
      if (method === 'GET') {
        return new Response(JSON.stringify([]), {
          status: 200,
          headers: { 'content-type': 'application/json' },
        })
      }
      return new Response(
        JSON.stringify({
          id: 'cat-1',
          code: null,
          name: 'Pets',
          type: 'expense',
          isBuiltIn: false,
          isArchived: url.endsWith('/archive'),
          iconKey: 'banknote',
          accentClass: 'bg-accent/10 text-accent',
          inUse: false,
        }),
        { status: method === 'POST' && url === '/api/v1/categories' ? 201 : 200, headers: { 'content-type': 'application/json' } },
      )
    }) as typeof fetch

    try {
      await categoriesApi.list({ includeArchived: true })
      await categoriesApi.create({ name: 'Pets', type: 'expense' })
      await categoriesApi.rename('cat-1', { name: 'Pet Care' })
      const archived = await categoriesApi.archive('cat-1')
      expect(archived.isArchived).toBe(true)
      const restored = await categoriesApi.restore('cat-1')
      expect(restored.isArchived).toBe(false)
      await categoriesApi.delete('cat-1')

      expect(calls.map((c) => `${c.method} ${c.url}`)).toEqual([
        'GET /api/v1/categories?includeArchived=true',
        'POST /api/v1/categories',
        'PATCH /api/v1/categories/cat-1',
        'POST /api/v1/categories/cat-1/archive',
        'POST /api/v1/categories/cat-1/restore',
        'DELETE /api/v1/categories/cat-1',
      ])
    } finally {
      globalThis.fetch = originalFetch
    }
  })

  test('mapCategoryDto preserves inUse and SettingsPage eligibility honors server flag with fallback', () => {
    const computeInUse = (
      cat: { id: string; isBuiltIn: boolean; inUse?: boolean },
      txs: Array<{ category?: string }>,
      budgets: Array<{ category: string }>,
    ) => !cat.isBuiltIn && (cat.inUse ?? isCategoryInUse(cat.id, txs, budgets))

    const usedFromApi = mapCategoryDto({
      id: 'cat-used',
      code: null,
      name: 'Coffee',
      type: 'expense',
      isBuiltIn: false,
      isArchived: false,
      iconKey: 'banknote',
      accentClass: 'bg-accent/10 text-accent',
      inUse: true,
    })
    expect(usedFromApi.inUse).toBe(true)
    expect(computeInUse(usedFromApi, [], [])).toBe(true)

    const unusedFromApi = mapCategoryDto({
      id: 'cat-unused',
      code: null,
      name: 'Pets',
      type: 'expense',
      isBuiltIn: false,
      isArchived: false,
      iconKey: 'banknote',
      accentClass: 'bg-accent/10 text-accent',
      inUse: false,
    })
    expect(unusedFromApi.inUse).toBe(false)
    expect(computeInUse(unusedFromApi, [{ category: 'cat-unused' }], [])).toBe(false)

    // Missing inUse falls back to local transaction/budget calculation
    expect(computeInUse({ id: 'cat-local', isBuiltIn: false }, [{ category: 'cat-local' }], [])).toBe(true)
    expect(computeInUse({ id: 'cat-local', isBuiltIn: false }, [], [{ category: 'cat-local' }])).toBe(true)
    expect(computeInUse({ id: 'cat-local', isBuiltIn: false }, [], [])).toBe(false)

    // Built-in categories are always non-deletable regardless of inUse
    const builtIn = mapCategoryDto({
      id: 'cat-builtin',
      code: 'food_dining',
      name: 'Food & Dining',
      type: 'expense',
      isBuiltIn: true,
      isArchived: false,
      iconKey: 'utensils',
      accentClass: 'bg-accent/10 text-accent',
      inUse: false,
    })
    expect(builtIn.isBuiltIn).toBe(true)
    expect(computeInUse(builtIn, [], [])).toBe(false)
  })
})
