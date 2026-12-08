import { useEffect, useRef } from 'react'
import { AlertTriangle, X } from 'lucide-react'
import type { BudgetProgress } from '../types'

const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

interface DeleteBudgetDialogProps {
  budget: BudgetProgress
  categoryName?: string
  monthLabel: string
  onClose: () => void
  onConfirm: (id: string) => void
}

/** Accessible confirmation dialog for deleting a monthly category budget. */
export function DeleteBudgetDialog({
  budget,
  categoryName,
  monthLabel,
  onClose,
  onConfirm,
}: DeleteBudgetDialogProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const cancelRef = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    const prevOverflow = document.body.style.overflow
    const prevPaddingRight = document.body.style.paddingRight
    const scrollbarWidth = window.innerWidth - document.documentElement.clientWidth
    document.body.style.overflow = 'hidden'
    if (scrollbarWidth > 0) document.body.style.paddingRight = `${scrollbarWidth}px`

    const previouslyFocused = document.activeElement as HTMLElement | null
    const raf = requestAnimationFrame(() => cancelRef.current?.focus())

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

      const nodes = Array.from(panel.querySelectorAll<HTMLElement>(FOCUSABLE)).filter(
        (el) => el.offsetParent !== null || el === document.activeElement,
      )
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

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      <div aria-hidden="true" onClick={onClose} className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" />

      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="delete-budget-title"
        className="relative flex w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        <div className="p-6">
          <header className="flex items-start justify-between gap-4">
            <div className="flex items-center gap-3">
              <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-neg/15 text-neg" aria-hidden="true">
                <AlertTriangle className="size-5" />
              </span>
              <h2 id="delete-budget-title" className="font-display text-lg font-medium tracking-tight text-foreground">
                Delete budget
              </h2>
            </div>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close delete budget dialog"
              className="grid size-9 shrink-0 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
            >
              <X className="size-5" />
            </button>
          </header>

          <p className="mt-4 text-sm leading-relaxed text-muted">
            Remove the <span className="font-medium text-foreground">{categoryName ?? budget.category}</span> budget for{' '}
            <span className="font-medium text-foreground">{monthLabel}</span>? Your transactions will remain
            untouched.
          </p>
        </div>

        <div className="flex gap-3 border-t border-border p-4 sm:p-5">
          <button
            ref={cancelRef}
            type="button"
            onClick={onClose}
            className="flex-1 rounded-xl border border-border px-3 py-2.5 text-sm font-semibold text-foreground transition-colors hover:bg-surface-2 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={() => onConfirm(budget.id)}
            className="flex-1 rounded-xl bg-neg px-3 py-2.5 text-sm font-semibold text-white transition-opacity hover:opacity-90 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-neg"
          >
            Delete budget
          </button>
        </div>
      </div>
    </div>
  )
}
