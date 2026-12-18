import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { X } from 'lucide-react'
import {
  BUILT_IN_CATEGORIES,
  getSelectableCategories,
  LEGACY_CATEGORY_ID_MAP,
  resolveCategory,
} from '../../../lib/categoryCatalog'
import type { Category } from '../../categories/types'
import type { Budget } from '../types'

const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

const MONTH_KEY_RE = /^\d{4}-(0[1-9]|1[0-2])$/
const MAX_LIMIT = 100_000_000

export interface BudgetFormValues {
  month: string
  category: string
  limit: number
}

interface BudgetFormProps {
  initial?: Budget
  defaultMonth: string
  existingBudgets: Budget[]
  categories?: readonly Category[]
  onClose: () => void
  onSubmit: (values: BudgetFormValues) => void
}

type Errors = Partial<Record<'month' | 'category' | 'limit', string>>

const inputCls =
  'w-full rounded-xl border border-border bg-surface-2 px-3.5 py-2.5 text-sm text-foreground placeholder:text-faint focus:border-accent focus:outline-none'
const labelCls = 'mb-1.5 block text-xs font-medium uppercase tracking-wider text-faint'

/**
 * Accessible Add/Edit Budget modal (desktop centered dialog, mobile bottom sheet).
 * Reuses the Quiet Money dialog pattern with scroll lock, focus restore, and Tab trap.
 */
export function BudgetForm({
  initial,
  defaultMonth,
  existingBudgets,
  categories: catalog = BUILT_IN_CATEGORIES,
  onClose,
  onSubmit,
}: BudgetFormProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const limitRef = useRef<HTMLInputElement>(null)
  const isEdit = !!initial

  const selectableOptions = useMemo(() => {
    const active = getSelectableCategories(catalog, 'expense').map((c) => ({
      id: c.id,
      label: c.name,
    }))
    if (!initial) return active
    if (active.some((c) => c.id === initial.category)) return active

    // Preserve historical archived or unknown legacy category when editing an existing budget.
    const resolved = resolveCategory(initial.category, catalog)
    const label = resolved.isArchived ? `${resolved.name} (Archived)` : resolved.name
    return [{ id: initial.category, label }, ...active]
  }, [catalog, initial])

  const [month, setMonth] = useState(initial?.month ?? defaultMonth)
  const [category, setCategory] = useState(
    () => initial?.category ?? selectableOptions[0]?.id ?? '',
  )
  const [limit, setLimit] = useState(initial !== undefined ? String(initial.limit) : '')
  const [errors, setErrors] = useState<Errors>({})

  useEffect(() => {
    const prevOverflow = document.body.style.overflow
    const prevPaddingRight = document.body.style.paddingRight
    const scrollbarWidth = window.innerWidth - document.documentElement.clientWidth
    document.body.style.overflow = 'hidden'
    if (scrollbarWidth > 0) document.body.style.paddingRight = `${scrollbarWidth}px`

    const previouslyFocused = document.activeElement as HTMLElement | null
    const raf = requestAnimationFrame(() => limitRef.current?.focus())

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

  function validate(): Errors {
    const next: Errors = {}
    const trimmedMonth = month.trim()

    if (!MONTH_KEY_RE.test(trimmedMonth)) {
      next.month = 'Choose a valid month (YYYY-MM)'
    }

    if (!selectableOptions.some((c) => c.id === category)) {
      next.category = 'Choose an expense category'
    } else if (MONTH_KEY_RE.test(trimmedMonth)) {
      const targetId = LEGACY_CATEGORY_ID_MAP[category] ?? category
      const duplicate = existingBudgets.some(
        (b) =>
          b.id !== initial?.id &&
          b.month === trimmedMonth &&
          (LEGACY_CATEGORY_ID_MAP[b.category] ?? b.category).toLowerCase() === targetId.toLowerCase(),
      )
      if (duplicate) {
        next.category = 'A budget for this category and month already exists'
      }
    }

    const rawLimit = limit.trim()
    const parsedLimit = Number(rawLimit)
    if (rawLimit === '' || !Number.isFinite(parsedLimit) || parsedLimit <= 0) {
      next.limit = 'Enter a budget limit greater than zero'
    } else if (!/^\d{1,9}(\.\d{1,2})?$/.test(rawLimit)) {
      next.limit = 'Use a number with up to 2 decimal places'
    } else if (parsedLimit > MAX_LIMIT) {
      next.limit = 'Budget limit cannot exceed ₹10,00,00,000'
    }

    return next
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const next = validate()
    setErrors(next)
    if (Object.keys(next).length > 0) return

    onSubmit({
      month: month.trim(),
      category,
      limit: Number(limit.trim()),
    })
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      <div aria-hidden="true" onClick={onClose} className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" />

      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="budget-form-title"
        className="relative flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        <form onSubmit={handleSubmit} noValidate className="flex min-h-0 flex-1 flex-col">
          <div className="min-h-0 flex-1 overflow-y-auto p-6">
            <header className="flex items-start justify-between gap-4">
              <div>
                <h2 id="budget-form-title" className="font-display text-lg font-medium tracking-tight text-foreground">
                  {isEdit ? 'Edit budget' : 'Add budget'}
                </h2>
                <p className="mt-0.5 text-sm text-muted">
                  {isEdit ? 'Update the monthly spending limit' : 'Set a monthly spending limit for a category'}
                </p>
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close budget form"
                className="grid size-9 shrink-0 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
              >
                <X className="size-5" />
              </button>
            </header>

            <div className="mt-5">
              <label htmlFor="budget-month" className={labelCls}>
                Month
              </label>
              <input
                id="budget-month"
                name="month"
                type="month"
                value={month}
                onChange={(e) => {
                  setMonth(e.target.value)
                  if (errors.month || errors.category) {
                    setErrors((s) => ({ ...s, month: undefined, category: undefined }))
                  }
                }}
                aria-invalid={!!errors.month}
                aria-describedby={errors.month ? 'budget-month-error' : undefined}
                className={`${inputCls} ${errors.month ? 'border-neg' : ''}`}
              />
              {errors.month && (
                <p id="budget-month-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.month}
                </p>
              )}
            </div>

            <div className="mt-4">
              <label htmlFor="budget-category" className={labelCls}>
                Expense category
              </label>
              <select
                id="budget-category"
                name="category"
                value={category}
                onChange={(e) => {
                  setCategory(e.target.value)
                  if (errors.category) setErrors((s) => ({ ...s, category: undefined }))
                }}
                aria-invalid={!!errors.category}
                aria-describedby={errors.category ? 'budget-category-error' : undefined}
                className={`${inputCls} ${errors.category ? 'border-neg' : ''}`}
              >
                {selectableOptions.length === 0 ? (
                  <option value="">No expense categories available</option>
                ) : (
                  selectableOptions.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.label}
                    </option>
                  ))
                )}
              </select>
              {errors.category && (
                <p id="budget-category-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.category}
                </p>
              )}
            </div>

            <div className="mt-4">
              <label htmlFor="budget-limit" className={labelCls}>
                Monthly limit
              </label>
              <div
                className={`flex items-center rounded-xl border bg-surface-2 px-3.5 focus-within:border-accent ${
                  errors.limit ? 'border-neg' : 'border-border'
                }`}
              >
                <span aria-hidden="true" className="text-lg font-medium tabular-nums text-faint">
                  ₹
                </span>
                <input
                  ref={limitRef}
                  id="budget-limit"
                  name="limit"
                  type="text"
                  inputMode="decimal"
                  autoComplete="off"
                  value={limit}
                  onChange={(e) => {
                    setLimit(e.target.value)
                    if (errors.limit) setErrors((s) => ({ ...s, limit: undefined }))
                  }}
                  placeholder="5000"
                  aria-invalid={!!errors.limit}
                  aria-describedby={errors.limit ? 'budget-limit-error' : undefined}
                  className="w-full bg-transparent px-2 py-2.5 font-display text-xl font-medium tracking-tight tabular-nums text-foreground placeholder:text-faint focus:outline-none"
                />
                <span aria-hidden="true" className="text-sm text-faint">
                  INR
                </span>
              </div>
              {errors.limit && (
                <p id="budget-limit-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.limit}
                </p>
              )}
            </div>
          </div>

          <div className="flex gap-3 border-t border-border p-4 sm:p-5">
            <button
              type="button"
              onClick={onClose}
              className="flex-1 rounded-xl border border-border px-3 py-2.5 text-sm font-semibold text-foreground transition-colors hover:bg-surface-2 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="flex-1 rounded-xl bg-accent px-3 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
            >
              {isEdit ? 'Save changes' : 'Add budget'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
