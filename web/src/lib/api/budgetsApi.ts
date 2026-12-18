import { apiRequest } from './client'
import type {
  BudgetListResponseDto,
  BudgetProgressResponseDto,
  BudgetRequestDto,
} from './types'

const BASE = '/api/v1/budgets'

export const budgetsApi = {
  list: (month?: string, signal?: AbortSignal) =>
    apiRequest<BudgetListResponseDto>(BASE, {
      query: { month },
      signal,
    }),

  getById: (id: string, signal?: AbortSignal) =>
    apiRequest<BudgetProgressResponseDto>(`${BASE}/${encodeURIComponent(id)}`, { signal }),

  create: (payload: BudgetRequestDto) =>
    apiRequest<BudgetProgressResponseDto>(BASE, { method: 'POST', body: payload }),

  update: (id: string, payload: BudgetRequestDto) =>
    apiRequest<BudgetProgressResponseDto>(`${BASE}/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    }),

  delete: (id: string) =>
    apiRequest<void>(`${BASE}/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}
