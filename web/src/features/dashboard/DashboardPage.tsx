import { useState } from 'react'
import { ArrowDownToLine, ArrowUpFromLine, PiggyBank } from 'lucide-react'
import { MONTHS, CURRENT_MONTH_INDEX } from './mockData'
import { PeriodSelector } from './components/PeriodSelector'
import { BalanceHero } from './components/BalanceHero'
import { KpiCard } from './components/KpiCard'
import { CashFlowChart } from './components/CashFlowChart'
import { SpendingBreakdown } from './components/SpendingBreakdown'
import { RecentTransactions } from './components/RecentTransactions'
import { AccountsOverview } from './components/AccountsOverview'
import { CHART } from './components/chartTheme'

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
export function DashboardPage() {
  const [index, setIndex] = useState(CURRENT_MONTH_INDEX)
  const [hidden, setHidden] = useState(false)

  const month = MONTHS[index]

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
        <BalanceHero month={month} hidden={hidden} onToggleHidden={() => setHidden((v) => !v)} />
      </div>

      {/* KPI cards */}
      {/* key={index} remounts cards on period change so sparklines re-read the new month's series. */}
      <div key={index} className="mt-6 grid gap-4 sm:grid-cols-3">
        <KpiCard
          label="Total income"
          value={month.income}
          trend={month.trends.income}
          spark={month.spark.income}
          icon={ArrowDownToLine}
          accentClass="bg-pos/10 text-pos"
          trendClass="text-pos"
          hidden={hidden}
        />
        <KpiCard
          label="Total expenses"
          value={month.expenses}
          trend={month.trends.expenses}
          spark={month.spark.expenses}
          icon={ArrowUpFromLine}
          accentClass="bg-neg/10 text-neg"
          trendClass="text-neg"
          hidden={hidden}
        />
        <KpiCard
          label="Net savings"
          value={month.savings}
          trend={month.trends.savings}
          spark={month.spark.savings}
          icon={PiggyBank}
          accentClass="bg-accent/10 text-accent"
          trendClass="text-accent"
          hidden={hidden}
        />
      </div>

      {/* Phase 2B — visualizations: cash flow + spending breakdown */}
      <div className="mt-6 grid gap-4 xl:grid-cols-12">
        {/* Cash flow panel */}
        <section className="rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-7">
          <div className="mb-5 flex items-start justify-between gap-4">
            <div>
              <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
                Cash flow
              </h3>
              <p className="mt-0.5 text-sm text-muted">Income and expenses, week by week</p>
            </div>
            <div className="flex items-center gap-3 text-xs text-muted">
              <span className="inline-flex items-center gap-1.5">
                <span className="size-2.5 rounded-full" style={{ backgroundColor: CHART.income }} aria-hidden="true" />
                Income
              </span>
              <span className="inline-flex items-center gap-1.5">
                <span className="size-2.5 rounded-full" style={{ backgroundColor: CHART.expense }} aria-hidden="true" />
                Expenses
              </span>
            </div>
          </div>
          <CashFlowChart month={month} />
        </section>

        {/* Spending breakdown panel */}
        <section className="rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-5">
          <div className="mb-5">
            <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
              Where it goes
            </h3>
            <p className="mt-0.5 text-sm text-muted">Spending by category this period</p>
          </div>
          <SpendingBreakdown month={month} />
        </section>
      </div>

      {/* Phase 2C — recent transactions + accounts overview */}
      <div className="mt-6 grid gap-4 xl:grid-cols-12">
        {/* Recent transactions panel */}
        <section className="rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-7">
          <div className="mb-4">
            <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
              Recent transactions
            </h3>
            <p className="mt-0.5 text-sm text-muted">The latest activity across your accounts</p>
          </div>
          <RecentTransactions />
        </section>

        {/* Accounts overview panel */}
        <section className="rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-5">
          <div className="mb-4">
            <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
              Accounts
            </h3>
            <p className="mt-0.5 text-sm text-muted">Balances across 6 accounts</p>
          </div>
          <AccountsOverview />
        </section>
      </div>
    </div>
  )
}
