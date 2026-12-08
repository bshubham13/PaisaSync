import { ArrowLeftRight, ArrowUpRight, Landmark } from 'lucide-react'
import { formatINR, formatSignedINR, formatShortDate } from '../../../lib/format'
import { categoryIcon } from '../../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import { useBreakpoint } from '../../../lib/useBreakpoint'
import type { Category } from '../../categories/types'
import { resolveTransactionClassification, type MockTransaction } from '../mockData'

function TransactionRow({
  tx,
  categories,
}: {
  tx: MockTransaction
  categories: readonly Category[]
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

  const accentClass =
    isTransfer || isLoan ? 'bg-info/10 text-info' : (resolved?.accentClass ?? 'bg-muted/15 text-muted')
  const subtitleLabel = isTransfer ? 'Transfer' : isLoan ? 'Loan received' : (resolved?.name ?? 'Other')

  return (
    <li className="flex items-center gap-3.5 rounded-xl px-2 py-2.5 transition-colors hover:bg-surface-2 sm:px-2.5">
      <span
        className={`grid size-9 shrink-0 place-items-center rounded-xl ${accentClass}`}
        aria-hidden="true"
      >
        <Icon className="size-4" />
      </span>

      <span className="flex min-w-0 flex-1 flex-col">
        <span className="truncate text-sm font-medium text-foreground">{tx.merchant}</span>
        <span className="text-xs text-faint">
          {subtitleLabel} · {formatShortDate(tx.date)}
        </span>
      </span>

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
