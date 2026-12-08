import { ArrowUpRight } from 'lucide-react'
import { formatSignedINR, formatShortDate } from '../../../lib/format'
import { categoryIcon } from '../../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import { useBreakpoint } from '../../../lib/useBreakpoint'
import type { Category } from '../../categories/types'
import type { MockTransaction } from '../mockData'

function TransactionRow({
  tx,
  categories,
}: {
  tx: MockTransaction
  categories: readonly Category[]
}) {
  const credit = tx.type === 'credit'
  const resolved = resolveCategory(tx.category, categories)
  const Icon = categoryIcon(resolved.iconKey)

  return (
    <li className="flex items-center gap-3.5 rounded-xl px-2 py-2.5 transition-colors hover:bg-surface-2 sm:px-2.5">
      <span
        className={`grid size-9 shrink-0 place-items-center rounded-xl ${resolved.accentClass}`}
        aria-hidden="true"
      >
        <Icon className="size-4" />
      </span>

      <span className="flex min-w-0 flex-1 flex-col">
        <span className="truncate text-sm font-medium text-foreground">{tx.merchant}</span>
        <span className="text-xs text-faint">
          {resolved.name} · {formatShortDate(tx.date)}
        </span>
      </span>

      {/* Type indicator + signed amount */}
      <span
        className={`flex shrink-0 items-center gap-1.5 text-sm font-semibold tabular-nums ${
          credit ? 'text-pos' : 'text-foreground'
        }`}
      >
        {credit ? (
          <ArrowUpRight className="size-3.5 text-pos" aria-hidden="true" />
        ) : (
          <ArrowUpRight className="size-3.5 rotate-90 text-faint" aria-hidden="true" />
        )}
        {formatSignedINR(tx.amount, credit)}
      </span>
    </li>
  )
}

/**
 * The 5 most recent transactions from the live ledger, newest first
 * (3 shown on narrow screens). Dates are compared as ISO calendar keys so
 * ordering is deterministic; equal dates break on descending id (mock ids and
 * newly-added ids both increase with recency), matching AppShell's prepend.
 */
export function RecentTransactions({
  transactions,
  categories = BUILT_IN_CATEGORIES,
  onViewAll,
}: {
  transactions: MockTransaction[]
  categories?: readonly Category[]
  onViewAll?: () => void
}) {
  const isWide = useBreakpoint(640)
  const sorted = [...transactions].sort(
    (a, b) => b.date.localeCompare(a.date) || b.id.localeCompare(a.id),
  )
  const visible = isWide ? sorted.slice(0, 5) : sorted.slice(0, 3)

  return (
    <div className="flex flex-col -m-1">
      <ul className="flex flex-col">
        {visible.map((tx) => (
          <TransactionRow key={tx.id} tx={tx} categories={categories} />
        ))}
      </ul>

      <button
        type="button"
        onClick={onViewAll}
        className="mt-1 inline-flex items-center justify-center gap-1.5 rounded-lg px-3 py-2 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground"
      >
        <ArrowUpRight className="size-3.5" aria-hidden="true" />
        View all transactions
      </button>
    </div>
  )
}
