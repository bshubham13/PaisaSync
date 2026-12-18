import type { CategoryType } from '../../features/categories/types'
import { apiRequest } from './client'
import type {
  CategoryResponseDto,
  CreateCategoryRequestDto,
  RenameCategoryRequestDto,
} from './types'

const BASE = '/api/v1/categories'

export const categoriesApi = {
  list: (
    params?: { type?: CategoryType; includeArchived?: boolean },
    signal?: AbortSignal,
  ) =>
    apiRequest<CategoryResponseDto[]>(BASE, {
      query: {
        type: params?.type,
        includeArchived: params?.includeArchived,
      },
      signal,
    }),

  getById: (id: string, signal?: AbortSignal) =>
    apiRequest<CategoryResponseDto>(`${BASE}/${encodeURIComponent(id)}`, { signal }),

  create: (payload: CreateCategoryRequestDto) =>
    apiRequest<CategoryResponseDto>(BASE, { method: 'POST', body: payload }),

  rename: (id: string, payload: RenameCategoryRequestDto) =>
    apiRequest<CategoryResponseDto>(`${BASE}/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      body: payload,
    }),

  archive: (id: string) =>
    apiRequest<CategoryResponseDto>(`${BASE}/${encodeURIComponent(id)}/archive`, {
      method: 'POST',
    }),

  restore: (id: string) =>
    apiRequest<CategoryResponseDto>(`${BASE}/${encodeURIComponent(id)}/restore`, {
      method: 'POST',
    }),

  delete: (id: string) =>
    apiRequest<void>(`${BASE}/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}
