import { useEffect, useRef, useState, type FormEvent } from 'react'
import { X } from 'lucide-react'
import type { TransactionType } from '../../dashboard/mockData'
import type { Account } from '../../accounts/types'
import type { Category } from '../../categories/types'
import { BUILT_IN_CATEGORIES, getSelectableCategories } from '../../../lib/categoryCatalog'

/** Elements that can receive focus — used by the keyboard focus trap. */
const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

/** Fields the user fills in. The parent owns id generation + list state. */
export interface TransactionFormValues {
  type: TransactionType
  amount: number
  merchant: string
  category: string
  accountId: string
  date: string
  description?: string
}

interface TransactionFormProps {
  accounts: Account[]
  categories?: readonly Category[]
  onClose: () => void
  onSubmit: (values: TransactionFormValues) => void
}

const MAX_AMOUNT = 10_000_000

function todayIso(): string {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

/** ISO string does not fall in the future (compared as calendar dates). */
function isFutureIso(iso: string): boolean {
  const d = new Date(`${iso}T00:00:00`)
  const today = new Date(`${todayIso()}T00:00:00`)
  return d.getTime() > today.getTime()
}

/** Shared field error object; a key present means that field is invalid. */
type Errors = Partial<Record<'type' | 'amount' | 'merchant' | 'category' | 'accountId' | 'date', string>>

const inputCls =
  'w-full rounded-xl border border-border bg-surface-2 px-3.5 py-2.5 text-sm text-foreground placeholder:text-faint focus:border-accent focus:outline-none'
const labelCls = 'mb-1.5 block text-xs font-medium uppercase tracking-wider text-faint'

/**
 * Phase 3C — Add Transaction form modal.
 * Desktop: centered dialog; mobile (<sm): bottom sheet. Reuses the Phase 3B
 * dialog pattern: scroll lock (with scrollbar compensation, no layout shift),
 * focus capture/restore, Tab trap, Escape/backdrop/X close.
 */
export function TransactionForm({
  accounts,
  categories: catalog = BUILT_IN_CATEGORIES,
  onClose,
  onSubmit,
}: TransactionFormProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const amountRef = useRef<HTMLInputElement>(null)

  const [type, setType] = useState<TransactionType>('debit')
  const [amount, setAmount] = useState('')
  const [merchant, setMerchant] = useState('')
  const [category, setCategory] = useState(
    () => getSelectableCategories(catalog, 'expense')[0]?.id ?? '',
  )
  const [accountId, setAccountId] = useState(accounts[0]?.id ?? '')
  const [date, setDate] = useState(todayIso())
  const [description, setDescription] = useState('')
  const [errors, setErrors] = useState<Errors>({})

  // Scroll lock (no layout shift) + focus capture on mount / restore on unmount.
  useEffect(() => {
    const prevOverflow = document.body.style.overflow
    const prevPaddingRight = document.body.style.paddingRight
    const scrollbarWidth = window.innerWidth - document.documentElement.clientWidth
    document.body.style.overflow = 'hidden'
    if (scrollbarWidth > 0) document.body.style.paddingRight = `${scrollbarWidth}px`

    const previouslyFocused = document.activeElement as HTMLElement | null
    const raf = requestAnimationFrame(() => amountRef.current?.focus())

    return () => {
      cancelAnimationFrame(raf)
      document.body.style.overflow = prevOverflow
      document.body.style.paddingRight = prevPaddingRight
      previouslyFocused?.focus?.()
    }
  }, [])

  // Escape close + Tab containment.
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

  // Switching Income/Expense resets the category to that type's first active category and
  // clears any stale category error.
  const categories = getSelectableCategories(catalog, type === 'credit' ? 'income' : 'expense')

  function changeType(next: TransactionType) {
    setType(next)
    const nextList = getSelectableCategories(catalog, next === 'credit' ? 'income' : 'expense')
    setCategory(nextList[0]?.id ?? '')
    if (errors.category) setErrors((e) => ({ ...e, category: undefined }))
  }

  function validate(): Errors {
    const next: Errors = {}

    const amt = Number(amount)
    if (amount.trim() === '' || !Number.isFinite(amt) || amt <= 0) {
      next.amount = 'Enter an amount greater than zero'
    } else if (!/^\d{1,8}(\.\d{1,2})?$/.test(amount.trim())) {
      next.amount = 'Use a number with up to 2 decimal places (max ₹1,00,00,000)'
    } else if (amt > MAX_AMOUNT) {
      next.amount = 'Amount cannot exceed ₹1,00,00,000'
    }

    if (!merchant.trim()) next.merchant = 'Enter a merchant or title'
    else if (merchant.trim().length > 60) next.merchant = 'Merchant must be 60 characters or fewer'

    if (!categories.some((c) => c.id === category)) next.category = 'Choose a category'

    if (accounts.length === 0) next.accountId = 'No accounts available'
    else if (!accountId || !accounts.some((a) => a.id === accountId)) next.accountId = 'Choose an account'

    if (!date) next.date = 'Choose a date'
    else if (isFutureIso(date)) next.date = 'Date cannot be in the future'

    return next
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const next = validate()
    setErrors(next)
    if (Object.keys(next).length > 0) return

    onSubmit({
      type,
      amount: Math.round(Number(amount) * 100) / 100,
      merchant: merchant.trim(),
      category,
      accountId,
      date,
      description: description.trim() ? description.trim() : undefined,
    })
  }

  const credit = type === 'credit'
  const amountError = errors.amount

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      {/* Backdrop */}
      <div aria-hidden="true" onClick={onClose} className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" />

      {/* Panel: bottom sheet on mobile, centered dialog on sm+ */}
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="add-title"
        className="relative flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        <form onSubmit={handleSubmit} noValidate className="flex min-h-0 flex-1 flex-col">
          {/* Scrollable body */}
          <div className="min-h-0 flex-1 overflow-y-auto p-6">
            <header className="flex items-start justify-between gap-4">
              <div>
                <h2 id="add-title" className="font-display text-lg font-medium tracking-tight text-foreground">
                  Add transaction
                </h2>
                <p className="mt-0.5 text-sm text-muted">Record income or an expense</p>
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close add transaction"
                className="grid size-9 shrink-0 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
              >
                <X className="size-5" />
              </button>
            </header>

            {/* Type switch */}
            <div role="tablist" aria-label="Transaction type" className="mt-5 inline-flex w-full rounded-xl border border-border bg-surface-2 p-1">
              {(
                [
                  { id: 'debit', label: 'Expense' },
                  { id: 'credit', label: 'Income' },
                ] as const
              ).map((opt) => {
                const active = type === opt.id
                return (
                  <button
                    key={opt.id}
                    type="button"
                    role="tab"
                    aria-selected={active}
                    onClick={() => changeType(opt.id)}
                    className={`flex-1 rounded-lg px-4 py-2 text-sm font-medium transition-colors ${
                      active
                        ? opt.id === 'credit'
                          ? 'bg-pos/15 text-pos shadow-sm'
                          : 'bg-surface text-foreground shadow-sm'
                        : 'text-muted hover:text-foreground'
                    }`}
                  >
                    {opt.label}
                  </button>
                )
              })}
            </div>

            {/* Amount — the visual focal point */}
            <div className="mt-6">
              <label htmlFor="amount" className={labelCls}>
                Amount
              </label>
              <div
                className={`flex items-center rounded-xl border bg-surface-2 px-3.5 focus-within:border-accent ${
                  amountError ? 'border-neg' : 'border-border'
                }`}
              >
                <span aria-hidden="true" className="text-xl font-medium tabular-nums text-faint">
                  ₹
                </span>
                <input
                  ref={amountRef}
                  id="amount"
                  name="amount"
                  type="text"
                  inputMode="decimal"
                  autoComplete="off"
                  value={amount}
                  onChange={(e) => {
                    setAmount(e.target.value)
                    if (errors.amount) setErrors((s) => ({ ...s, amount: undefined }))
                  }}
                  placeholder="0"
                  aria-invalid={!!amountError}
                  aria-describedby={amountError ? 'amount-error' : undefined}
                  className={`w-full bg-transparent px-2 py-2.5 font-display text-2xl font-medium tracking-tight tabular-nums text-foreground placeholder:text-faint focus:outline-none ${
                    credit ? 'text-pos' : ''
                  }`}
                />
                <span aria-hidden="true" className="text-sm text-faint">
                  INR
                </span>
              </div>
              {amountError && (
                <p id="amount-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {amountError}
                </p>
              )}
            </div>

            {/* Merchant */}
            <div className="mt-4">
              <label htmlFor="merchant" className={labelCls}>
                Merchant / title
              </label>
              <input
                id="merchant"
                name="merchant"
                type="text"
                value={merchant}
                onChange={(e) => {
                  setMerchant(e.target.value)
                  if (errors.merchant) setErrors((s) => ({ ...s, merchant: undefined }))
                }}
                placeholder="e.g. Swiggy, Rent, Salary"
                aria-invalid={!!errors.merchant}
                aria-describedby={errors.merchant ? 'merchant-error' : undefined}
                className={`${inputCls} ${errors.merchant ? 'border-neg' : ''}`}
              />
              {errors.merchant && (
                <p id="merchant-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.merchant}
                </p>
              )}
            </div>

            {/* Category / Account — two-up on sm+ */}
            <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label htmlFor="category" className={labelCls}>
                  Category
                </label>
                <select
                  id="category"
                  name="category"
                  value={category}
                  disabled={categories.length === 0}
                  onChange={(e) => {
                    setCategory(e.target.value)
                    if (errors.category) setErrors((s) => ({ ...s, category: undefined }))
                  }}
                  aria-invalid={!!errors.category}
                  aria-describedby={errors.category ? 'category-error' : undefined}
                  className={`${inputCls} ${errors.category ? 'border-neg' : ''}`}
                >
                  {categories.length === 0 ? (
                    <option value="">No categories available</option>
                  ) : (
                    categories.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.name}
                      </option>
                    ))
                  )}
                </select>
                {errors.category && (
                  <p id="category-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                    {errors.category}
                  </p>
                )}
              </div>

              <div>
                <label htmlFor="account" className={labelCls}>
                  Account
                </label>
                <select
                  id="account"
                  name="account"
                  value={accountId}
                  disabled={accounts.length === 0}
                  onChange={(e) => {
                    setAccountId(e.target.value)
                    if (errors.accountId) setErrors((s) => ({ ...s, accountId: undefined }))
                  }}
                  aria-invalid={!!errors.accountId}
                  aria-describedby={errors.accountId ? 'account-error' : undefined}
                  className={`${inputCls} ${errors.accountId ? 'border-neg' : ''} ${accounts.length === 0 ? 'opacity-60' : ''}`}
                >
                  {accounts.length === 0 ? (
                    <option value="">No accounts available</option>
                  ) : (
                    accounts.map((a) => (
                      <option key={a.id} value={a.id}>
                        {a.name}
                      </option>
                    ))
                  )}
                </select>
                {errors.accountId && (
                  <p id="account-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                    {errors.accountId}
                  </p>
                )}
              </div>
            </div>

            {/* Date */}
            <div className="mt-4">
              <label htmlFor="date" className={labelCls}>
                Date
              </label>
              <input
                id="date"
                name="date"
                type="date"
                value={date}
                onChange={(e) => {
                  setDate(e.target.value)
                  if (errors.date) setErrors((s) => ({ ...s, date: undefined }))
                }}
                max={todayIso()}
                aria-invalid={!!errors.date}
                aria-describedby={errors.date ? 'date-error' : undefined}
                className={`${inputCls} ${errors.date ? 'border-neg' : ''}`}
              />
              {errors.date && (
                <p id="date-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.date}
                </p>
              )}
            </div>

            {/* Description (optional) */}
            <div className="mt-4">
              <label htmlFor="description" className={labelCls}>
                Description <span className="normal-case text-faint">(optional)</span>
              </label>
              <textarea
                id="description"
                name="description"
                rows={2}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                maxLength={240}
                placeholder="Add a note (visible in search and details)"
                className={`${inputCls} resize-none`}
              />
            </div>
          </div>

          {/* Sticky footer with actions */}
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
              Add transaction
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
