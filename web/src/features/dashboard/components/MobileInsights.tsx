import { useState } from 'react'
import { CashFlowChart, type CashFlowEntry } from './CashFlowChart'
import { SpendingBreakdown, type SpendingCategoryEntry } from './SpendingBreakdown'
import { CHART } from './chartTheme'

type InsightsMode = 'cashflow' | 'spending'

interface MobileInsightsProps {
  cashFlow: readonly CashFlowEntry[]
  categories: readonly SpendingCategoryEntry[]
  cashFlowSubtitle?: string
}

const MODES: { id: InsightsMode; label: string }[] = [
  { id: 'cashflow', label: 'Cash flow' },
  { id: 'spending', label: 'Spending' },
]

/**
 * Phase 2B visualizations (Cash Flow + Spending Breakdown).
 *
 * Desktop (`xl`+): both panels side-by-side, exactly as originally approved.
 * Mobile/tablet (below `xl`): combined into a single "Insights" section with a
 * segmented switch, showing one visualization at a time to cut vertical length.
 * The desktop markup is rendered by a separate block so each layout is fully
 * isolated and neither depends on the other.
 */
export function MobileInsights({
  cashFlow,
  categories,
  cashFlowSubtitle = 'Income and expenses, week by week',
}: MobileInsightsProps) {
  const [mode, setMode] = useState<InsightsMode>('cashflow')

  // --- Desktop layout (xl+): the two original panels, untouched. ---
  const desktop = (
    <div className="mt-6 grid gap-4 xl:grid-cols-12">
      {/* Cash flow panel */}
      <section className="rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-7">
        <div className="mb-5 flex items-start justify-between gap-4">
          <div>
            <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
              Cash flow
            </h3>
            <p className="mt-0.5 text-sm text-muted">{cashFlowSubtitle}</p>
          </div>
          <div className="flex items-center gap-3 text-xs text-muted">
            <span className="inline-flex items-center gap-1.5">
              <span
                className="size-2.5 rounded-full"
                style={{ backgroundColor: CHART.income }}
                aria-hidden="true"
              />
              Income
            </span>
            <span className="inline-flex items-center gap-1.5">
              <span
                className="size-2.5 rounded-full"
                style={{ backgroundColor: CHART.expense }}
                aria-hidden="true"
              />
              Expenses
            </span>
          </div>
        </div>
        <CashFlowChart cashFlow={cashFlow} />
      </section>

      {/* Spending breakdown panel */}
      <section className="rounded-2xl border border-border bg-surface p-5 sm:p-6 xl:col-span-5">
        <div className="mb-5">
          <h3 className="font-display text-lg font-medium tracking-tight text-foreground">
            Where it goes
          </h3>
          <p className="mt-0.5 text-sm text-muted">Spending by category this period</p>
        </div>
        <SpendingBreakdown categories={categories} />
      </section>
    </div>
  )

  // --- Mobile/tablet layout (< xl): one shared Insights panel with a switch. ---
  const mobile = (
    <section className="mt-6 rounded-2xl border border-border bg-surface p-5">
      <div className="mb-4">
        <h3 className="font-display text-lg font-medium tracking-tight text-foreground">Insights</h3>
        <p className="mt-0.5 text-sm text-muted">Cash flow and spending, at a glance</p>
      </div>

      {/* Segmented switch */}
      <div
        role="tablist"
        aria-label="Insights view"
        className="mb-5 inline-flex w-full rounded-xl border border-border bg-surface-2 p-1"
      >
        {MODES.map((m) => {
          const active = mode === m.id
          return (
            <button
              key={m.id}
              type="button"
              role="tab"
              aria-selected={active}
              aria-controls={`insight-panel-${m.id}`}
              onClick={() => setMode(m.id)}
              className={`flex-1 rounded-lg px-3 py-2 text-sm font-medium transition-colors ${
                active
                  ? 'bg-surface text-foreground shadow-sm'
                  : 'text-muted hover:text-foreground'
              }`}
            >
              {m.label}
            </button>
          )
        })}
      </div>

      <div
        id={`insight-panel-${mode}`}
        role="tabpanel"
        aria-label={mode === 'cashflow' ? 'Cash flow' : 'Spending breakdown'}
      >
        {mode === 'cashflow' ? <CashFlowChart cashFlow={cashFlow} /> : <SpendingBreakdown categories={categories} />}
      </div>
    </section>
  )

  return (
    <>
      <div className="hidden xl:block">{desktop}</div>
      <div className="xl:hidden">{mobile}</div>
    </>
  )
}

