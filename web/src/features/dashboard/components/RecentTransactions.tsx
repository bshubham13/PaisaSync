import { ArrowUpRight } from 'lucide-react'
import { formatSignedINR, formatShortDate } from '../../../lib/format'
import { categoryMeta } from '../../../lib/categoryMeta'
import { useBreakpoint } from '../../../lib/useBreakpoint'
import {
  RECENT_TRANSACTIONS,
  type MockTransaction,
} from '../mockData'

function TransactionRow({ tx }: { tx: MockTransaction }) {
  const credit = tx.type === 'credit'
  const meta = categoryMeta(tx.category)
  const Icon = meta.icon

  return (
    <li className="flex items-center gap-3.5 rounded-xl px-2 py-2.5 transition-colors hover:bg-surface-2 sm:px-2.5">
      <span
        className={`grid size-9 shrink-0 place-items-center rounded-xl ${meta.accentClass}`}
        aria-hidden="true"
      >
        <Icon className="size-4" />
      </span>

      <span className="flex min-w-0 flex-1 flex-col">
        <span className="truncate text-sm font-medium text-foreground">{tx.merchant}</span>
        <span className="text-xs text-faint">
          {tx.category} · {formatShortDate(tx.date)}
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

/** Phase 2C — the 5 most recent mock transactions (3 shown on narrow screens). */
export function RecentTransactions({ onViewAll }: { onViewAll?: () => void }) {
  const isWide = useBreakpoint(640)
  const visible = isWide ? RECENT_TRANSACTIONS : RECENT_TRANSACTIONS.slice(0, 3)

  return (
    <div className="flex flex-col -m-1">
      <ul className="flex flex-col">
        {visible.map((tx) => (
          <TransactionRow key={tx.id} tx={tx} />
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
