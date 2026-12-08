import { useEffect, useRef } from 'react'
import { ArrowDownToLine, ArrowLeftRight, ArrowUpFromLine, Landmark, Pencil, Trash2, X } from 'lucide-react'
import { categoryIcon } from '../../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import { formatFullDate, formatINR, formatSignedINR } from '../../../lib/format'
import { resolveTransactionClassification, type MockTransaction } from '../../dashboard/mockData'
import type { Account } from '../../accounts/types'
import type { Category } from '../../categories/types'

interface TransactionDetailsProps {
  tx: MockTransaction
  accounts: Account[]
  categories?: readonly Category[]
  onClose: () => void
  onEdit?: (tx: MockTransaction) => void
  onDelete?: (id: string) => void
}

/** Elements that can receive focus — used by the keyboard focus trap. */
const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

/**
 * Transaction detail dialog (desktop centered dialog, mobile bottom sheet).
 * Supports EXPENSE, INCOME, TRANSFER, and LOAN_RECEIVED, plus optional Edit/Delete actions.
 */
export function TransactionDetails({
  tx,
  accounts,
  categories = BUILT_IN_CATEGORIES,
  onClose,
  onEdit,
  onDelete,
}: TransactionDetailsProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const closeRef = useRef<HTMLButtonElement>(null)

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
    isTransfer || isLoan
      ? 'bg-info/10 text-info'
      : (resolved?.accentClass ?? 'bg-muted/15 text-muted')

  const resolveAccountName = (id?: string) =>
    accounts.find((a) => a.id === id)?.name ?? 'Unknown account'

  useEffect(() => {
    const prevOverflow = document.body.style.overflow
    const prevPaddingRight = document.body.style.paddingRight
    const scrollbarWidth = window.innerWidth - document.documentElement.clientWidth
    document.body.style.overflow = 'hidden'
    if (scrollbarWidth > 0) document.body.style.paddingRight = `${scrollbarWidth}px`

    const previouslyFocused = document.activeElement as HTMLElement | null
    const raf = requestAnimationFrame(() => closeRef.current?.focus())

    return () => {
      cancelAnimationFrame(raf)
      document.body.style.overflow = prevOverflow
      document.body.style.paddingRight = prevPaddingRight
      previouslyFocused?.focus?.()
    }
  }, [])

  useEffect(() => {
    const panel = panelRef.current
    if (!panel) return

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.preventDefault()
        onClose()
        return
      }
      if (e.key !== 'Tab') return

      const nodes = Array.from(
        panel.querySelectorAll<HTMLElement>(FOCUSABLE),
      ).filter((el) => el.offsetParent !== null || el === document.activeElement)
      if (nodes.length === 0) return

      const first = nodes[0]
      const last = nodes[nodes.length - 1]
      const active = document.activeElement as HTMLElement | null

      if (e.shiftKey) {
        if (active === first || !panel.contains(active)) {
          e.preventDefault()
          last.focus()
        }
      } else if (active === last || !panel.contains(active)) {
        e.preventDefault()
        first.focus()
      }
    }

    document.addEventListener('keydown', onKeyDown, true)
    return () => document.removeEventListener('keydown', onKeyDown, true)
  }, [onClose])

  const metaRows: { label: string; value: string }[] = isTransfer
    ? [
        { label: 'Type', value: 'Transfer' },
        { label: 'From account', value: resolveAccountName(tx.fromAccountId) },
        { label: 'To account', value: resolveAccountName(tx.toAccountId) },
        { label: 'Date', value: formatFullDate(tx.date) },
      ]
    : isLoan
      ? [
          { label: 'Type', value: 'Loan received' },
          { label: 'Lender / Source', value: tx.merchant },
          { label: 'Receiving account', value: resolveAccountName(tx.accountId) },
          { label: 'Date', value: formatFullDate(tx.date) },
        ]
      : [
          { label: 'Type', value: isIncome ? 'Income' : 'Expense' },
          {
            label: 'Category',
            value: resolved?.isArchived ? `${resolved.name} (Archived)` : (resolved?.name ?? 'Other'),
          },
          { label: 'Date', value: formatFullDate(tx.date) },
          { label: 'Account', value: resolveAccountName(tx.accountId) },
        ]

  const headerLabel = isTransfer
    ? 'Transfer'
    : isLoan
      ? 'Loan received'
      : isIncome
        ? 'Income'
        : 'Expense'

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      <div
        aria-hidden="true"
        onClick={onClose}
        className="absolute inset-0 bg-black/50 backdrop-blur-[2px]"
      />

      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="tx-detail-title"
        className="relative flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        <div className="min-h-0 flex-1 overflow-y-auto p-6">
          <header className="flex items-start justify-between gap-4">
            <div className="flex items-center gap-3">
              <span
                className={`grid size-11 shrink-0 place-items-center rounded-xl ${accentClass}`}
                aria-hidden="true"
              >
                <Icon className="size-5" />
              </span>
              <span
                className={`text-xs font-semibold uppercase tracking-wider ${
                  isIncome ? 'text-pos' : isTransfer || isLoan ? 'text-info' : 'text-muted'
                }`}
              >
                {headerLabel}
              </span>
            </div>
            <button
              ref={closeRef}
              type="button"
              onClick={onClose}
              aria-label="Close transaction details"
              className="grid size-9 shrink-0 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
            >
              <X className="size-5" />
            </button>
          </header>

          <h2
            id="tx-detail-title"
            className="mt-4 font-display text-xl font-semibold tracking-tight text-foreground"
          >
            {tx.merchant}
          </h2>

          <p
            className={`mt-2 font-display text-3xl font-medium tracking-tight tabular-nums ${
              isIncome ? 'text-pos' : isLoan ? 'text-info' : 'text-foreground'
            }`}
          >
            {isTransfer ? formatINR(tx.amount) : formatSignedINR(tx.amount, isIncome || isLoan)}
          </p>

          <div className="mt-6 rounded-xl bg-surface-2 p-4">
            <p className="text-xs font-medium uppercase tracking-wider text-faint">Description</p>
            <p className="mt-1 text-sm text-foreground">
              {tx.description?.trim() ? tx.description : 'No description added'}
            </p>
          </div>

          <dl className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
            {metaRows.map((row) => (
              <div key={row.label} className="rounded-xl border border-border p-4">
                <dt className="flex items-center gap-1.5 text-xs font-medium uppercase tracking-wider text-faint">
                  {row.label === 'Type' &&
                    (isTransfer ? (
                      <ArrowLeftRight aria-hidden="true" className="size-3.5 text-info" />
                    ) : isLoan ? (
                      <Landmark aria-hidden="true" className="size-3.5 text-info" />
                    ) : isIncome ? (
                      <ArrowDownToLine aria-hidden="true" className="size-3.5 text-pos" />
                    ) : (
                      <ArrowUpFromLine aria-hidden="true" className="size-3.5 text-neg" />
                    ))}
                  {row.label}
                </dt>
                <dd className="mt-1 break-words text-sm font-medium text-foreground">
                  {row.value}
                </dd>
              </div>
            ))}
          </dl>
        </div>

        {(onEdit || onDelete) && (
          <div className="flex gap-3 border-t border-border p-4 sm:p-5">
            {onEdit && (
              <button
                type="button"
                onClick={() => onEdit(tx)}
                className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-xl border border-border px-3 py-2.5 text-sm font-semibold text-foreground transition-colors hover:bg-surface-2 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
              >
                <Pencil className="size-4" aria-hidden="true" />
                Edit
              </button>
            )}
            {onDelete && (
              <button
                type="button"
                onClick={() => onDelete(tx.id)}
                className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-xl border border-neg/30 bg-neg/10 px-3 py-2.5 text-sm font-semibold text-neg transition-colors hover:bg-neg/20 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-neg"
              >
                <Trash2 className="size-4" aria-hidden="true" />
                Delete
              </button>
            )}
          </div>
        )}
      </div>
    </div>
  )
}
