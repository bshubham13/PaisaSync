import { apiRequest } from './client'
import type {
  PagedTransactionResponseDto,
  TransactionListParams,
  TransactionRequestDto,
  TransactionResponseDto,
} from './types'

const BASE = '/api/v1/transactions'
const MAX_PAGE_SIZE = 100

export const transactionsApi = {
  list: (params?: TransactionListParams, signal?: AbortSignal) =>
    apiRequest<PagedTransactionResponseDto>(BASE, {
      query: {
        classification: params?.classification,
        accountId: params?.accountId,
        categoryId: params?.categoryId,
        fromDate: params?.fromDate,
        toDate: params?.toDate,
        q: params?.q,
        page: params?.page,
        size: params?.size,
        sort: params?.sort,
      },
      signal,
    }),

  /** Fetches every page matching `params` so no transactions are silently truncated. */
  listAll: async (
    params?: Omit<TransactionListParams, 'page' | 'size'>,
    signal?: AbortSignal,
  ): Promise<TransactionResponseDto[]> => {
    const all: TransactionResponseDto[] = []
    let page = 0
    while (true) {
      const response = await transactionsApi.list(
        {
          ...params,
          page,
          size: MAX_PAGE_SIZE,
          sort: params?.sort ?? 'txDate,desc',
        },
        signal,
      )
      all.push(...response.items)
      if (!response.hasNext || response.items.length === 0) {
        break
      }
      page += 1
    }
    return all
  },

  getById: (id: string, signal?: AbortSignal) =>
    apiRequest<TransactionResponseDto>(`${BASE}/${encodeURIComponent(id)}`, { signal }),

  create: (payload: TransactionRequestDto) =>
    apiRequest<TransactionResponseDto>(BASE, { method: 'POST', body: payload }),

  update: (id: string, payload: TransactionRequestDto) =>
    apiRequest<TransactionResponseDto>(`${BASE}/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    }),

  delete: (id: string) =>
    apiRequest<void>(`${BASE}/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}
