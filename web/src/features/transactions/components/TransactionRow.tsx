import { ArrowUpRight } from 'lucide-react'
import { categoryMeta } from '../../../lib/categoryMeta'
import { formatSignedINR, formatShortDate } from '../../../lib/format'
import type { MockTransaction } from '../../dashboard/mockData'

/** A single transaction row, matching the dashboard's row visual language. */
export function TransactionRow({ tx }: { tx: MockTransaction }) {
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
        <span className="truncate text-xs text-faint">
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
