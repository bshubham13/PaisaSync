import { useEffect, useMemo, useState } from 'react'
import { TrendingUp } from 'lucide-react'
import { formatINR } from '../../lib/format'
import {
  computeAnalyticsInsights,
  computeCategoryExpenses,
  computeFinancialOverview,
  computeMonthlyComparison,
  computeSpendingTrend,
  filterTransactionsByTimeframe,
  getAvailableMonths,
  type AnalyticsInsights,
  type AnalyticsTimeframe,
  type CategoryExpense,
  type FinancialOverview,
  type MonthlyComparisonPoint,
  type SpendingTrend,
} from '../../lib/analytics'
import {
  analyticsApi,
  mapAnalyticsInsightsDto,
  mapCategoryExpenseDto,
  mapFinancialOverviewDto,
  mapMonthlyComparisonDto,
  mapSpendingTrendDto,
} from '../../lib/api'
import { BUILT_IN_CATEGORIES } from '../../lib/categoryCatalog'
import type { Category } from '../categories/types'
import type { MockTransaction } from '../dashboard/mockData'
import { CategoryAnalysisChart } from './components/CategoryAnalysisChart'
import { MonthlyComparisonChart } from './components/MonthlyComparisonChart'
import { SpendingTrendChart } from './components/SpendingTrendChart'
import { InsightsPanel } from './components/InsightsPanel'

const PRESET_TIMEFRAMES: { id: AnalyticsTimeframe; label: string }[] = [
  { id: 'all', label: 'All time' },
  { id: '3m', label: 'Last 3 months' },
  { id: '6m', label: 'Last 6 months' },
  { id: '12m', label: 'Last 12 months' },
]

const monthLabelFmt = new Intl.DateTimeFormat('en-IN', { month: 'long', year: 'numeric' })

function formatMonthOption(monthKey: string): string {
  const [yStr, mStr] = monthKey.split('-')
  const d = new Date(Number(yStr), Number(mStr) - 1, 1)
  return Number.isNaN(d.getTime()) ? monthKey : monthLabelFmt.format(d)
}

interface AnalyticsPageProps {
  transactions: MockTransaction[]
  categories?: readonly Category[]
  /** When true, fetches all analytics directly from the backend REST API. */
  apiMode?: boolean
}

const EMPTY_OVERVIEW: FinancialOverview = {
  income: 0,
  expenses: 0,
  savings: 0,
  savingsRate: null,
  transactionCount: 0,
}
const EMPTY_TREND: SpendingTrend = { granularity: 'monthly', points: [] }
const EMPTY_INSIGHTS: AnalyticsInsights = {
  topCategory: null,
  largestExpense: null,
  averageDailySpend: 0,
  activeSpendingDays: 0,
  monthOverMonth: null,
}

/** Phase 7 — Financial Analytics powered by live AppShell transactions or backend API. */
export function AnalyticsPage({
  transactions,
  categories: catalog = BUILT_IN_CATEGORIES,
  apiMode = false,
}: AnalyticsPageProps) {
  const [timeframe, setTimeframe] = useState<AnalyticsTimeframe>('all')
  const [apiMonths, setApiMonths] = useState<string[]>([])
  const [apiOverview, setApiOverview] = useState<FinancialOverview>(EMPTY_OVERVIEW)
  const [apiCategories, setApiCategories] = useState<CategoryExpense[]>([])
  const [apiMonthly, setApiMonthly] = useState<MonthlyComparisonPoint[]>([])
  const [apiTrend, setApiTrend] = useState<SpendingTrend>(EMPTY_TREND)
  const [apiInsights, setApiInsights] = useState<AnalyticsInsights>(EMPTY_INSIGHTS)
  const [apiLoading, setApiLoading] = useState(false)
  const [apiError, setApiError] = useState<string | null>(null)
  const [reloadToken, setReloadToken] = useState(0)

  useEffect(() => {
    if (!apiMode) return
    const controller = new AbortController()
    setApiLoading(true)
    setApiError(null)

    Promise.all([
      analyticsApi.months(controller.signal),
      analyticsApi.overview(timeframe, controller.signal),
      analyticsApi.categories(timeframe, controller.signal),
      analyticsApi.monthly(timeframe, controller.signal),
      analyticsApi.trend(timeframe, controller.signal),
      analyticsApi.insights(timeframe, controller.signal),
    ])
      .then(([monthsDto, overviewDto, categoriesDto, monthlyDto, trendDto, insightsDto]) => {
        if (controller.signal.aborted) return
        setApiMonths(monthsDto)
        setApiOverview(mapFinancialOverviewDto(overviewDto))
        setApiCategories(categoriesDto.map(mapCategoryExpenseDto))
        setApiMonthly(monthlyDto.map(mapMonthlyComparisonDto))
        setApiTrend(mapSpendingTrendDto(trendDto))
        setApiInsights(mapAnalyticsInsightsDto(insightsDto))
        setApiLoading(false)
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return
        setApiError(err instanceof Error ? err.message : 'Could not load analytics')
        setApiLoading(false)
      })

    return () => controller.abort()
  }, [apiMode, timeframe, transactions, reloadToken])

  const mockAvailableMonths = useMemo(() => getAvailableMonths(transactions), [transactions])
  const filtered = useMemo(
    () => (apiMode ? [] : filterTransactionsByTimeframe(transactions, timeframe)),
    [apiMode, transactions, timeframe],
  )
  const mockOverview = useMemo(
    () => (apiMode ? EMPTY_OVERVIEW : computeFinancialOverview(filtered)),
    [apiMode, filtered],
  )
  const mockCategories = useMemo(
    () => (apiMode ? [] : computeCategoryExpenses(filtered)),
    [apiMode, filtered],
  )
  const mockMonthlyComparison = useMemo(
    () => (apiMode ? [] : computeMonthlyComparison(filtered)),
    [apiMode, filtered],
  )
  const mockSpendingTrend = useMemo(
    () => (apiMode ? EMPTY_TREND : computeSpendingTrend(filtered, timeframe)),
    [apiMode, filtered, timeframe],
  )
  const mockInsights = useMemo(
    () => (apiMode ? EMPTY_INSIGHTS : computeAnalyticsInsights(filtered)),
    [apiMode, filtered],
  )

  const availableMonths = apiMode ? apiMonths : mockAvailableMonths
  const overview = apiMode ? apiOverview : mockOverview
  const categories = apiMode ? apiCategories : mockCategories
  const monthlyComparison = apiMode ? apiMonthly : mockMonthlyComparison
  const spendingTrend = apiMode ? apiTrend : mockSpendingTrend
  const insights = apiMode ? apiInsights : mockInsights

  const isPreset = PRESET_TIMEFRAMES.some((p) => p.id === timeframe)
  const customMonthValue = isPreset ? '' : timeframe

  if (apiMode && apiError) {
    return (
      <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
        <div
          role="alert"
          className="flex items-center justify-between gap-3 rounded-xl border border-border bg-surface px-4 py-3 text-sm text-foreground"
        >
          <span>{apiError}</span>
          <button
            type="button"
            onClick={() => setReloadToken((t) => t + 1)}
            className="rounded-lg border border-border px-3 py-1 text-xs font-medium text-foreground hover:bg-surface-2"
          >
            Retry
          </button>
        </div>
      </div>
    )
  }

  if (apiMode && apiLoading && apiMonths.length === 0) {
    return (
      <div className="mx-auto w-full max-w-6xl px-4 py-8 text-sm text-faint sm:px-6 sm:py-10">
        Loading analytics…
      </div>
    )
  }

  if (apiMode ? apiMonths.length === 0 : transactions.length === 0) {
    return (
      <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
        <section className="flex flex-col items-center rounded-2xl border border-border bg-surface px-6 py-16 text-center">
          <span className="grid size-14 place-items-center rounded-2xl border border-border bg-surface-2 text-accent">
            <TrendingUp className="size-6" />
          </span>
          <h2 className="mt-5 font-display text-xl font-medium tracking-tight text-foreground">
            No transactions to analyze
          </h2>
          <p className="mt-2 max-w-md text-sm leading-relaxed text-muted">
            Add income or expense transactions to view category breakdowns, monthly comparisons, and spending trends.
          </p>
        </section>
      </div>
    )
  }

  return (
    <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      {/* Timeframe selector */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div
          role="group"
          aria-label="Analytics timeframe"
          className="inline-flex flex-wrap items-center gap-1 rounded-xl border border-border bg-surface p-1"
        >
          {PRESET_TIMEFRAMES.map((opt) => {
            const active = timeframe === opt.id
            return (
              <button
                key={opt.id}
                type="button"
                aria-pressed={active}
                onClick={() => setTimeframe(opt.id)}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-colors focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent ${
                  active
                    ? 'bg-accent text-on-accent'
                    : 'text-muted hover:bg-surface-2 hover:text-foreground'
                }`}
              >
                {opt.label}
              </button>
            )
          })}
        </div>

        <div className="flex items-center gap-2">
          <label htmlFor="analytics-custom-month" className="text-xs font-medium text-faint">
            Month:
          </label>
          <select
            id="analytics-custom-month"
            aria-label="Custom month"
            value={customMonthValue}
            onChange={(e) => setTimeframe(e.target.value || 'all')}
            className="rounded-xl border border-border bg-surface px-3 py-1.5 text-xs font-medium text-foreground focus:border-accent focus:outline-none"
          >
            <option value="">All / preset</option>
            {availableMonths
              .slice()
              .reverse()
              .map((m) => (
                <option key={m} value={m}>
                  {formatMonthOption(m)}
                </option>
              ))}
          </select>
        </div>
      </div>

      {/* Overview KPIs */}
      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <section className="rounded-2xl border border-border bg-surface p-5">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Total income</p>
          <p className="mt-2 font-display text-2xl font-medium tracking-tight tabular-nums text-pos sm:text-3xl">
            {formatINR(overview.income)}
          </p>
          <p className="mt-1 text-xs text-faint">Credits in selected period</p>
        </section>

        <section className="rounded-2xl border border-border bg-surface p-5">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Total expenses</p>
          <p className="mt-2 font-display text-2xl font-medium tracking-tight tabular-nums text-foreground sm:text-3xl">
            {formatINR(overview.expenses)}
          </p>
          <p className="mt-1 text-xs text-faint">Debits only</p>
        </section>

        <section className="rounded-2xl border border-border bg-surface p-5">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Net savings</p>
          <p
            className={`mt-2 font-display text-2xl font-medium tracking-tight tabular-nums sm:text-3xl ${
              overview.savings >= 0 ? 'text-pos' : 'text-neg'
            }`}
          >
            {overview.savings < 0 ? `−${formatINR(Math.abs(overview.savings))}` : formatINR(overview.savings)}
          </p>
          <p className="mt-1 text-xs text-faint">Income minus expenses</p>
        </section>

        <section className="rounded-2xl border border-border bg-surface p-5">
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">Savings rate</p>
          <p
            className={`mt-2 font-display text-2xl font-medium tracking-tight tabular-nums sm:text-3xl ${
              overview.savingsRate === null
                ? 'text-faint'
                : overview.savingsRate >= 0
                  ? 'text-accent'
                  : 'text-neg'
            }`}
          >
            {overview.savingsRate !== null ? `${overview.savingsRate.toFixed(1)}%` : '—'}
          </p>
          <p className="mt-1 text-xs text-faint">
            {overview.transactionCount}{' '}
            {overview.transactionCount === 1 ? 'transaction' : 'transactions'}
          </p>
        </section>
      </div>

      {/* Charts: Monthly Comparison + Adaptive Spending Trend */}
      <div className="mt-6 grid gap-4 xl:grid-cols-12">
        <section className="min-w-0 rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-6">
          <div className="mb-4">
            <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
              Income vs. expenses
            </h3>
            <p className="mt-0.5 text-sm text-muted">Chronological monthly comparison</p>
          </div>
          <MonthlyComparisonChart data={monthlyComparison} />
        </section>

        <section className="min-w-0 rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-6">
          <div className="mb-4 flex items-start justify-between gap-2">
            <div>
              <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
                Spending trend
              </h3>
              <p className="mt-0.5 text-sm text-muted">
                {spendingTrend.granularity === 'daily'
                  ? 'Daily expense movement'
                  : 'Monthly expense movement'}
              </p>
            </div>
            <span className="rounded-full border border-border bg-surface-2 px-2.5 py-0.5 text-[11px] font-medium capitalize text-muted">
              {spendingTrend.granularity}
            </span>
          </div>
          <SpendingTrendChart trend={spendingTrend} />
        </section>
      </div>

      {/* Category-wise expense analysis */}
      <section className="mt-6 rounded-2xl border border-border bg-surface p-5 sm:p-6">
        <div className="mb-4">
          <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
            Category breakdown
          </h3>
          <p className="mt-0.5 text-sm text-muted">Debit expenses grouped by category</p>
        </div>
        <CategoryAnalysisChart
          categories={categories}
          totalExpenses={overview.expenses}
          catalog={catalog}
        />
      </section>

      {/* Deterministic insights */}
      <section className="mt-6">
        <div className="mb-3">
          <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
            Financial insights
          </h3>
          <p className="mt-0.5 text-sm text-muted">Derived directly from your transactions</p>
        </div>
        <InsightsPanel insights={insights} categories={catalog} />
      </section>
    </div>
  )
}
