import { useState } from 'react'
import { ArrowDownToLine, ArrowUpFromLine, PiggyBank } from 'lucide-react'
import { MONTHS, CURRENT_MONTH_INDEX, summarizeTransactions, type MockTransaction } from './mockData'
import { sumAccountBalances } from '../../lib/accountBalance'
import { BUILT_IN_CATEGORIES } from '../../lib/categoryCatalog'
import type { AccountWithBalance } from '../accounts/types'
import type { Budget } from '../budgets/types'
import type { Category } from '../categories/types'
import { PeriodSelector } from './components/PeriodSelector'
import { BalanceHero } from './components/BalanceHero'
import { KpiCard } from './components/KpiCard'
import { MobileInsights } from './components/MobileInsights'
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

/**
 * Phase 2A — Dashboard head. Greeting + period navigation, the total-balance
 * hero, and the three income/expense/savings KPI cards. All figures are mock.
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
  const [index, setIndex] = useState(CURRENT_MONTH_INDEX)
  const [hidden, setHidden] = useState(false)

  const month = MONTHS[index]
  // KPI figures come from the live transaction ledger for the selected month.
  // Total balance comes from the live derived account balances.
  const summary = summarizeTransactions(transactions, month.key)
  const totalBalance = sumAccountBalances(accounts)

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
        <PeriodSelector index={index} onChange={setIndex} />
      </div>

      {/* Balance hero */}
      <div className="mt-6">
        <BalanceHero
          month={month}
          totalBalance={totalBalance}
          accountCount={accounts.length}
          hidden={hidden}
          onToggleHidden={() => setHidden((v) => !v)}
        />
      </div>

      {/* KPI cards — mobile: horizontally swipeable; sm+: 3-col grid */}
      {/* key={index} remounts cards on period change so sparklines re-read the new month's series. */}
      <div
        key={index}
        className="mt-6 -mx-4 flex snap-x snap-mandatory gap-4 overflow-x-auto px-4 pb-1 sm:mx-0 sm:grid sm:grid-cols-3 sm:gap-4 sm:overflow-visible sm:px-0 sm:pb-0"
      >
        <div className="w-[82%] max-w-[19rem] shrink-0 snap-center sm:w-auto sm:max-w-none">
          <KpiCard
            label="Total income"
            value={summary.income}
            trend={month.trends.income}
            spark={month.spark.income}
            icon={ArrowDownToLine}
            accentClass="bg-pos/10 text-pos"
            trendClass="text-pos"
            hidden={hidden}
          />
        </div>
        <div className="w-[82%] max-w-[19rem] shrink-0 snap-center sm:w-auto sm:max-w-none">
          <KpiCard
            label="Total expenses"
            value={summary.expenses}
            trend={month.trends.expenses}
            spark={month.spark.expenses}
            icon={ArrowUpFromLine}
            accentClass="bg-neg/10 text-neg"
            trendClass="text-neg"
            hidden={hidden}
          />
        </div>
        <div className="w-[82%] max-w-[19rem] shrink-0 snap-center sm:w-auto sm:max-w-none">
          <KpiCard
            label="Net savings"
            value={summary.savings}
            trend={month.trends.savings}
            spark={month.spark.savings}
            icon={PiggyBank}
            accentClass="bg-accent/10 text-accent"
            trendClass="text-accent"
            hidden={hidden}
          />
        </div>
      </div>

      {/* Phase 2B — visualizations: cash flow + spending breakdown (desktop),
          combined into a switchable Insights panel on smaller screens */}
      <MobileInsights month={month} />

      {/* Phase 2C — recent transactions + accounts overview */}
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

      {/* Phase 6 — Monthly budgets overview */}
      <section className="mt-6 rounded-2xl border border-border bg-surface p-5 sm:p-6">
        <div className="mb-4">
          <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
            Monthly budgets
          </h3>
          <p className="mt-0.5 text-sm text-muted">
            Category spending limits for {month.month} {month.year}
          </p>
        </div>
        <BudgetsOverview
          budgets={budgets}
          transactions={transactions}
          categories={categories}
          monthKey={month.key}
          monthLabel={`${month.month} ${month.year}`}
          onViewBudgets={onNavigateBudgets}
        />
      </section>
    </div>
  )
}
