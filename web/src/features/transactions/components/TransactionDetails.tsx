import { useEffect, useRef } from 'react'
import { ArrowDownToLine, ArrowUpFromLine, X } from 'lucide-react'
import { categoryIcon } from '../../../lib/categoryMeta'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../../lib/categoryCatalog'
import { formatFullDate, formatSignedINR } from '../../../lib/format'
import type { MockTransaction } from '../../dashboard/mockData'
import type { Account } from '../../accounts/types'
import type { Category } from '../../categories/types'

interface TransactionDetailsProps {
  tx: MockTransaction
  accounts: Account[]
  categories?: readonly Category[]
  onClose: () => void
}

/** Elements that can receive focus — used by the keyboard focus trap. */
const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

/**
 * Phase 3B — read-only transaction detail dialog.
 * Desktop: centered dialog. Mobile (<sm): bottom sheet. Self-contained a11y:
 * locks background scroll (with scrollbar compensation, so no layout shift),
 * captures and restores focus, traps Tab inside, and closes on Escape/backdrop.
 */
export function TransactionDetails({
  tx,
  accounts,
  categories = BUILT_IN_CATEGORIES,
  onClose,
}: TransactionDetailsProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const closeRef = useRef<HTMLButtonElement>(null)

  const credit = tx.type === 'credit'
  const resolved = resolveCategory(tx.category, categories)
  const Icon = categoryIcon(resolved.iconKey)

  // Resolve account name from the live accounts list.
  const accountName = accounts.find((a) => a.id === tx.accountId)?.name ?? 'Unknown account'

  // Background scroll lock (no layout shift) + focus capture/restore on mount/unmount.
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
      // Return focus to the row that opened the dialog.
      previouslyFocused?.focus?.()
    }
  }, [])

  // Escape close + Tab containment (keyboard navigation stays inside the dialog).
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

  const metaRows: { label: string; value: string }[] = [
    { label: 'Type', value: credit ? 'Income' : 'Expense' },
    {
      label: 'Category',
      value: resolved.isArchived ? `${resolved.name} (Archived)` : resolved.name,
    },
    { label: 'Date', value: formatFullDate(tx.date) },
    { label: 'Account', value: accountName },
  ]

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      {/* Backdrop */}
      <div
        aria-hidden="true"
        onClick={onClose}
        className="absolute inset-0 bg-black/50 backdrop-blur-[2px]"
      />

      {/* Panel: bottom sheet on mobile, centered dialog on sm+ */}
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="tx-detail-title"
        className="relative flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        {/* Scrollable body */}
        <div className="min-h-0 flex-1 overflow-y-auto p-6">
          <header className="flex items-start justify-between gap-4">
            <div className="flex items-center gap-3">
              <span
                className={`grid size-11 shrink-0 place-items-center rounded-xl ${resolved.accentClass}`}
                aria-hidden="true"
              >
                <Icon className="size-5" />
              </span>
              <span className={`text-xs font-semibold uppercase tracking-wider ${credit ? 'text-pos' : 'text-muted'}`}>
                {credit ? 'Income' : 'Expense'}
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
              credit ? 'text-pos' : 'text-foreground'
            }`}
          >
            {formatSignedINR(tx.amount, credit)}
          </p>

          {/* Description */}
          <div className="mt-6 rounded-xl bg-surface-2 p-4">
            <p className="text-xs font-medium uppercase tracking-wider text-faint">Description</p>
            <p className="mt-1 text-sm text-foreground">
              {tx.description?.trim() ? tx.description : 'No description added'}
            </p>
          </div>

          {/* Meta grid */}
          <dl className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
            {metaRows.map((row) => (
              <div key={row.label} className="rounded-xl border border-border p-4">
                <dt className="flex items-center gap-1.5 text-xs font-medium uppercase tracking-wider text-faint">
                  {row.label === 'Type' &&
                    (credit ? (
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
      </div>
    </div>
  )
}
