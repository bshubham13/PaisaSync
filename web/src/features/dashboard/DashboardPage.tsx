import { useState } from 'react'
import { ArrowDownToLine, ArrowUpFromLine, PiggyBank } from 'lucide-react'
import { MONTHS, CURRENT_MONTH_INDEX } from './mockData'
import { PeriodSelector } from './components/PeriodSelector'
import { BalanceHero } from './components/BalanceHero'
import { KpiCard } from './components/KpiCard'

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
    </div>
  )
}
