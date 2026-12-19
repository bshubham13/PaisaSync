import { useEffect, useMemo, useState } from 'react'
import { ArrowDownToLine, ArrowUpFromLine, PiggyBank } from 'lucide-react'
import {
  MONTHS,
  CURRENT_MONTH_INDEX,
  isCurrentMonth,
  summarizeTransactions,
  type MockTransaction,
} from './mockData'
import {
  buildDashboardMonths,
  formatMonthLabel,
  formatShortMonthLabel,
  getCurrentMonthKey,
} from './dashboardPeriod'
import { sumAccountBalances } from '../../lib/accountBalance'
import { analyticsApi } from '../../lib/api/analyticsApi'
import { isApiModeEnabled } from '../../lib/api/config'
import {
  mapCategoryExpenseDto,
  mapFinancialOverviewDto,
  mapMonthlyComparisonDto,
} from '../../lib/api/mappers'
import { BUILT_IN_CATEGORIES } from '../../lib/categoryCatalog'
import type { AccountWithBalance } from '../accounts/types'
import type { Budget } from '../budgets/types'
import type { Category } from '../categories/types'
import { PeriodSelector } from './components/PeriodSelector'
import { BalanceHero } from './components/BalanceHero'
import { KpiCard } from './components/KpiCard'
import { MobileInsights } from './components/MobileInsights'
import type { CashFlowEntry } from './components/CashFlowChart'
import type { SpendingCategoryEntry } from './components/SpendingBreakdown'
import { RecentTransactions } from './components/RecentTransactions'
import { AccountsOverview } from './components/AccountsOverview'
import { BudgetsOverview } from './components/BudgetsOverview'

function greeting(): string {
  const h = new Date().getHours()
  if (h < 5) return 'Good night'
  if (h < 12) return 'Good morning'
  if (h < 17) return 'Good afternoon'
  if (h < 21) return 'Good evening'
  return 'Good night'
}

interface ApiDashboardState {
  income: number | null
  expenses: number | null
  savings: number | null
  categories: SpendingCategoryEntry[]
  cashFlow: CashFlowEntry[]
}

const EMPTY_API_STATE: ApiDashboardState = {
  income: null,
  expenses: null,
  savings: null,
  categories: [],
  cashFlow: [],
}

/**
 * Dashboard page.
 * - API mode: uses real current calendar month, /api/v1/analytics/* endpoints, and server-derived account balances.
 * - Mock mode: preserves existing demo data in mockData.ts.
 */
export function DashboardPage({
  transactions,
  accounts,
  budgets,
  categories = BUILT_IN_CATEGORIES,
  onNavigateTransactions,
  onNavigateAccounts,
  onNavigateBudgets,
}: {
  transactions: MockTransaction[]
  accounts: AccountWithBalance[]
  budgets: Budget[]
  categories?: readonly Category[]
  onNavigateTransactions?: () => void
  onNavigateAccounts?: () => void
  onNavigateBudgets?: () => void
}) {
  const apiMode = isApiModeEnabled()
  const currentMonthKey = useMemo(() => getCurrentMonthKey(), [])

  // Mock-mode period state
  const [mockIndex, setMockIndex] = useState(CURRENT_MONTH_INDEX)
  const [hidden, setHidden] = useState(false)

  // API-mode period & analytics state
  const [apiMonths, setApiMonths] = useState<string[]>(() => [currentMonthKey])
  const [selectedMonth, setSelectedMonth] = useState<string>(currentMonthKey)
  const [apiState, setApiState] = useState<ApiDashboardState>(EMPTY_API_STATE)

  useEffect(() => {
    if (!apiMode) return
    const controller = new AbortController()
    analyticsApi
      .months(controller.signal)
      .then((months) => {
        if (!controller.signal.aborted) {
          setApiMonths(buildDashboardMonths(months, currentMonthKey))
        }
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setApiMonths((prev) => buildDashboardMonths(prev, currentMonthKey))
        }
      })
    return () => controller.abort()
  }, [apiMode, currentMonthKey, transactions])

  useEffect(() => {
    if (!apiMode) return
    const controller = new AbortController()
    setApiState((prev) => ({
      ...prev,
      income: null,
      expenses: null,
      savings: null,
    }))

    Promise.all([
      analyticsApi.overview(selectedMonth, controller.signal),
      analyticsApi.categories(selectedMonth, controller.signal),
      analyticsApi.monthly('all', controller.signal),
    ])
      .then(([ovDto, catDtos, monthlyDtos]) => {
        if (controller.signal.aborted) return
        const ov = mapFinancialOverviewDto(ovDto)
        const cats = catDtos
          .map(mapCategoryExpenseDto)
          .map((c) => ({ name: c.category, value: c.amount }))
        const cashFlow = monthlyDtos
          .map(mapMonthlyComparisonDto)
          .map((m) => ({
            day: formatShortMonthLabel(m.monthKey),
            income: m.income,
            expenses: m.expenses,
          }))
        setApiState({
          income: ov.income,
          expenses: ov.expenses,
          savings: ov.savings,
          categories: cats,
          cashFlow,
        })
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setApiState(EMPTY_API_STATE)
        }
      })

    return () => controller.abort()
  }, [apiMode, selectedMonth, transactions])

  const totalBalance = sumAccountBalances(accounts)

  const mockMonth = MONTHS[mockIndex]
  const mockSummary = summarizeTransactions(transactions, mockMonth.key)

  const activeMonthKey = apiMode ? selectedMonth : mockMonth.key
  const activeMonthLabel = apiMode
    ? formatMonthLabel(selectedMonth)
    : `${mockMonth.month} ${mockMonth.year}`

  const apiMonthIndex = apiMonths.indexOf(selectedMonth)
  const periodLabel = apiMode
    ? formatMonthLabel(selectedMonth)
    : isCurrentMonth(mockMonth)
      ? 'This month'
      : `${mockMonth.month} ${mockMonth.year}`
  const canPrev = apiMode
    ? apiMonthIndex >= 0 && apiMonthIndex < apiMonths.length - 1
    : mockIndex > 0
  const canNext = apiMode ? apiMonthIndex > 0 : mockIndex < MONTHS.length - 1
  const handlePrev = () => {
    if (apiMode) {
      if (apiMonthIndex >= 0 && apiMonthIndex < apiMonths.length - 1) {
        setSelectedMonth(apiMonths[apiMonthIndex + 1])
      }
    } else if (mockIndex > 0) {
      setMockIndex(mockIndex - 1)
    }
  }
  const handleNext = () => {
    if (apiMode) {
      if (apiMonthIndex > 0) {
        setSelectedMonth(apiMonths[apiMonthIndex - 1])
      }
    } else if (mockIndex < MONTHS.length - 1) {
      setMockIndex(mockIndex + 1)
    }
  }

  const incomeValue = apiMode ? apiState.income : mockSummary.income
  const expensesValue = apiMode ? apiState.expenses : mockSummary.expenses
  const savingsValue = apiMode ? apiState.savings : mockSummary.savings

  return (
    <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      {/* Header: greeting + period selector */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">
            {greeting()}
          </p>
          <h2 className="mt-1 font-display text-2xl font-medium tracking-tight text-foreground sm:text-3xl">
            Your money, one clear picture.
          </h2>
        </div>
        <PeriodSelector
          label={periodLabel}
          canPrev={canPrev}
          canNext={canNext}
          onPrev={handlePrev}
          onNext={handleNext}
        />
      </div>

      {/* Balance hero */}
      <div className="mt-6">
        <BalanceHero
          totalBalance={totalBalance}
          accountCount={accounts.length}
          trend={apiMode ? null : mockMonth.trends.balance}
          hidden={hidden}
          onToggleHidden={() => setHidden((v) => !v)}
        />
      </div>

      {/* KPI cards — mobile: horizontally swipeable; sm+: 3-col grid */}
      <div
        key={activeMonthKey}
        className="mt-6 -mx-4 flex snap-x snap-mandatory gap-4 overflow-x-auto px-4 pb-1 sm:mx-0 sm:grid sm:grid-cols-3 sm:gap-4 sm:overflow-visible sm:px-0 sm:pb-0"
      >
        <div className="w-[82%] max-w-[19rem] shrink-0 snap-center sm:w-auto sm:max-w-none">
          <KpiCard
            label="Total income"
            value={incomeValue}
            trend={apiMode ? null : mockMonth.trends.income}
            spark={apiMode ? null : mockMonth.spark.income}
            icon={ArrowDownToLine}
            accentClass="bg-pos/10 text-pos"
            trendClass="text-pos"
            hidden={hidden}
          />
        </div>
        <div className="w-[82%] max-w-[19rem] shrink-0 snap-center sm:w-auto sm:max-w-none">
          <KpiCard
            label="Total expenses"
            value={expensesValue}
            trend={apiMode ? null : mockMonth.trends.expenses}
            spark={apiMode ? null : mockMonth.spark.expenses}
            icon={ArrowUpFromLine}
            accentClass="bg-neg/10 text-neg"
            trendClass="text-neg"
            hidden={hidden}
          />
        </div>
        <div className="w-[82%] max-w-[19rem] shrink-0 snap-center sm:w-auto sm:max-w-none">
          <KpiCard
            label="Net savings"
            value={savingsValue}
            trend={apiMode ? null : mockMonth.trends.savings}
            spark={apiMode ? null : mockMonth.spark.savings}
            icon={PiggyBank}
            accentClass="bg-accent/10 text-accent"
            trendClass="text-accent"
            hidden={hidden}
          />
        </div>
      </div>

      {/* Visualizations: cash flow + spending breakdown */}
      <MobileInsights
        cashFlow={apiMode ? apiState.cashFlow : mockMonth.cashFlow}
        categories={apiMode ? apiState.categories : mockMonth.categories}
        cashFlowSubtitle={
          apiMode ? 'Monthly income and expenses' : 'Income and expenses, week by week'
        }
      />

      {/* Recent transactions + accounts overview */}
      <div className="mt-6 grid gap-4 xl:grid-cols-12">
        {/* Recent transactions panel */}
        <section className="min-w-0 rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-7">
          <div className="mb-4">
            <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
              Recent transactions
            </h3>
            <p className="mt-0.5 text-sm text-muted">The latest activity across your accounts</p>
          </div>
          <RecentTransactions
            transactions={transactions}
            categories={categories}
            onViewAll={onNavigateTransactions}
          />
        </section>

        {/* Accounts overview panel */}
        <section className="min-w-0 rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-5">
          <div className="mb-4">
            <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
              Accounts
            </h3>
            <p className="mt-0.5 text-sm text-muted">
              Balances across {accounts.length} {accounts.length === 1 ? 'account' : 'accounts'}
            </p>
          </div>
          <AccountsOverview accounts={accounts} onViewAll={onNavigateAccounts} />
        </section>
      </div>

      {/* Monthly budgets overview */}
      <section className="mt-6 rounded-2xl border border-border bg-surface p-5 sm:p-6">
        <div className="mb-4">
          <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
            Monthly budgets
          </h3>
          <p className="mt-0.5 text-sm text-muted">
            Category spending limits for {activeMonthLabel}
          </p>
        </div>
        <BudgetsOverview
          budgets={budgets}
          transactions={transactions}
          categories={categories}
          monthKey={activeMonthKey}
          monthLabel={activeMonthLabel}
          onViewBudgets={onNavigateBudgets}
        />
      </section>
    </div>
  )
}
