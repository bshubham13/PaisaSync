import type { AnalyticsTimeframe } from '../analytics'
import { apiRequest } from './client'
import type {
  AnalyticsInsightsResponseDto,
  CategoryExpenseResponseDto,
  FinancialOverviewResponseDto,
  MonthlyComparisonResponseDto,
  SpendingTrendResponseDto,
} from './types'

const BASE = '/api/v1/analytics'

export const analyticsApi = {
  months: (signal?: AbortSignal) =>
    apiRequest<string[]>(`${BASE}/months`, { signal }),

  overview: (timeframe: AnalyticsTimeframe = 'all', signal?: AbortSignal) =>
    apiRequest<FinancialOverviewResponseDto>(`${BASE}/overview`, {
      query: { timeframe },
      signal,
    }),

  categories: (timeframe: AnalyticsTimeframe = 'all', signal?: AbortSignal) =>
    apiRequest<CategoryExpenseResponseDto[]>(`${BASE}/categories`, {
      query: { timeframe },
      signal,
    }),

  monthly: (timeframe: AnalyticsTimeframe = 'all', signal?: AbortSignal) =>
    apiRequest<MonthlyComparisonResponseDto[]>(`${BASE}/monthly`, {
      query: { timeframe },
      signal,
    }),

  trend: (timeframe: AnalyticsTimeframe = 'all', signal?: AbortSignal) =>
    apiRequest<SpendingTrendResponseDto>(`${BASE}/trend`, {
      query: { timeframe },
      signal,
    }),

  insights: (timeframe: AnalyticsTimeframe = 'all', signal?: AbortSignal) =>
    apiRequest<AnalyticsInsightsResponseDto>(`${BASE}/insights`, {
      query: { timeframe },
      signal,
    }),
}
