import { Eye, EyeOff, TrendingUp } from 'lucide-react'
import { formatINR, formatPercent } from '../../../lib/format'

interface BalanceHeroProps {
  totalBalance: number
  accountCount: number
  trend?: number | null
  hidden: boolean
  onToggleHidden: () => void
}

/**
 * Total Balance hero — the dashboard's focal point.
 * A restrained radial accent glow (the sole gradient in the identity)
 * behind an ember-gold-tinted surface makes the number feel significant.
 */
export function BalanceHero({
  totalBalance,
  accountCount,
  trend = null,
  hidden,
  onToggleHidden,
}: BalanceHeroProps) {
  const hasTrend = trend !== null && trend !== undefined && Number.isFinite(trend)
  const up = (trend ?? 0) >= 0

  return (
    <section className="relative overflow-hidden rounded-2xl border border-border bg-surface">
      {/* Restrained radial luminosity in the top-right (tokens, not noise). */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            'radial-gradient(90% 110% at 100% 0%, rgba(232,177,92,0.14), transparent 55%)',
        }}
      />

      <div className="relative flex flex-col gap-5 p-6 sm:p-8">
        <div className="flex flex-col gap-2 sm:flex-row sm:items-start sm:justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-faint">
              Total balance
            </p>
            <p className="mt-0.5 text-sm text-muted">Across all accounts</p>
          </div>
          <button
            type="button"
            onClick={onToggleHidden}
            aria-pressed={hidden}
            className="inline-flex items-center gap-1.5 self-start rounded-lg border border-border bg-background px-2.5 py-1.5 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            {hidden ? <EyeOff className="size-3.5" /> : <Eye className="size-3.5" />}
            {hidden ? 'Show' : 'Hide'}
          </button>
        </div>

        <div>
          <p className="font-display text-4xl font-medium tracking-tight tabular-nums text-foreground sm:text-5xl">
            {hidden ? '₹ ••••••' : formatINR(totalBalance)}
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
          {hasTrend && (
            <span
              className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-xs font-medium tabular-nums ${
                up
                  ? 'border-pos/25 bg-pos/10 text-pos'
                  : 'border-neg/25 bg-neg/10 text-neg'
              }`}
            >
              <TrendingUp className={`size-3.5 ${up ? '' : 'rotate-180'}`} />
              {formatPercent(trend)}
              <span className="font-normal text-faint">vs last month</span>
            </span>
          )}
          <span className="text-xs text-faint">
            {accountCount} {accountCount === 1 ? 'account' : 'accounts'} · no debts
          </span>
        </div>
      </div>
    </section>
  )
}
