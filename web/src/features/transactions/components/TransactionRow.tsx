import { ArrowLeftRight, ArrowUpRight, ChevronRight, Landmark } from 'lucide-react'
import { categoryIcon } from '../../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import { formatINR, formatSignedINR, formatShortDate } from '../../../lib/format'
import type { Category } from '../../categories/types'
import { resolveTransactionClassification, type MockTransaction } from '../../dashboard/mockData'

/** A single transaction row, matching the dashboard's row visual language. */
export function TransactionRow({
  tx,
  categories = BUILT_IN_CATEGORIES,
  onSelect,
}: {
  tx: MockTransaction
  categories?: readonly Category[]
  onSelect: (id: string) => void
}) {
  const classification = resolveTransactionClassification(tx)
  const isTransfer = classification === 'TRANSFER'
  const isLoan = classification === 'LOAN_RECEIVED'
  const isIncome = classification === 'INCOME'

  const resolved = !isTransfer && !isLoan ? resolveCategory(tx.category, categories) : null
  const Icon = isTransfer
    ? ArrowLeftRight
    : isLoan
      ? Landmark
      : categoryIcon(resolved?.iconKey ?? 'banknote')

  const accentClass = isTransfer || isLoan ? 'bg-info/10 text-info' : (resolved?.accentClass ?? 'bg-muted/15 text-muted')
  const subtitleLabel = isTransfer ? 'Transfer' : isLoan ? 'Loan received' : (resolved?.name ?? 'Other')

  return (
    <li>
      <button
        type="button"
        onClick={() => onSelect(tx.id)}
        className="flex w-full cursor-pointer items-center gap-3.5 rounded-xl px-2 py-2.5 text-left transition-colors hover:bg-surface-2 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent sm:px-2.5"
      >
        <span
          className={`grid size-9 shrink-0 place-items-center rounded-xl ${accentClass}`}
          aria-hidden="true"
        >
          <Icon className="size-4" />
        </span>

      <span className="flex min-w-0 flex-1 flex-col">
        <span className="truncate text-sm font-medium text-foreground">{tx.merchant}</span>
        <span className="truncate text-xs text-faint">
          {subtitleLabel} · {formatShortDate(tx.date)}
        </span>
      </span>

      {/* Type indicator + amount */}
      <span
        className={`flex shrink-0 items-center gap-1.5 text-sm font-semibold tabular-nums ${
          isIncome ? 'text-pos' : isLoan ? 'text-info' : 'text-foreground'
        }`}
      >
        {isTransfer ? (
          <ArrowLeftRight className="size-3.5 text-info" aria-hidden="true" />
        ) : isIncome ? (
          <ArrowUpRight className="size-3.5 text-pos" aria-hidden="true" />
        ) : isLoan ? (
          <ArrowUpRight className="size-3.5 text-info" aria-hidden="true" />
        ) : (
          <ArrowUpRight className="size-3.5 rotate-90 text-faint" aria-hidden="true" />
        )}
        {isTransfer ? formatINR(tx.amount) : formatSignedINR(tx.amount, isIncome || isLoan)}
        </span>

        <ChevronRight className="size-4 shrink-0 text-faint" aria-hidden="true" />
      </button>
    </li>
  )
}
