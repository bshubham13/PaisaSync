import { apiRequest } from './client'
import type { AccountRequestDto, AccountResponseDto } from './types'

const BASE = '/api/v1/accounts'

export const accountsApi = {
  list: (signal?: AbortSignal) => apiRequest<AccountResponseDto[]>(BASE, { signal }),

  getById: (id: string, signal?: AbortSignal) =>
    apiRequest<AccountResponseDto>(`${BASE}/${encodeURIComponent(id)}`, { signal }),

  create: (payload: AccountRequestDto) =>
    apiRequest<AccountResponseDto>(BASE, { method: 'POST', body: payload }),

  update: (id: string, payload: AccountRequestDto) =>
    apiRequest<AccountResponseDto>(`${BASE}/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    }),

  delete: (id: string) =>
    apiRequest<void>(`${BASE}/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}
