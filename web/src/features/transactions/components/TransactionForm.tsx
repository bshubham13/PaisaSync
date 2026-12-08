import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { X } from 'lucide-react'
import {
  resolveTransactionClassification,
  type MockTransaction,
  type TransactionClassification,
  type TransactionType,
} from '../../dashboard/mockData'
import type { Account } from '../../accounts/types'
import type { Category } from '../../categories/types'
import {
  BUILT_IN_CATEGORIES,
  getSelectableCategories,
  resolveCategory,
} from '../../../lib/categoryCatalog'

/** Elements that can receive focus — used by the keyboard focus trap. */
const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

/** Fields the user fills in. AppShell owns id generation + persistence. */
export interface TransactionFormValues {
  type: TransactionType
  classification: TransactionClassification
  amount: number
  merchant: string
  category?: string
  accountId?: string
  fromAccountId?: string
  toAccountId?: string
  date: string
  description?: string
}

interface TransactionFormProps {
  initial?: MockTransaction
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

type Errors = Partial<
  Record<
    'classification' | 'amount' | 'merchant' | 'category' | 'accountId' | 'fromAccountId' | 'toAccountId' | 'date',
    string
  >
>

const inputCls =
  'w-full rounded-xl border border-border bg-surface-2 px-3.5 py-2.5 text-sm text-foreground placeholder:text-faint focus:border-accent focus:outline-none'
const labelCls = 'mb-1.5 block text-xs font-medium uppercase tracking-wider text-faint'

const CLASSIFICATION_TABS: { id: TransactionClassification; label: string }[] = [
  { id: 'EXPENSE', label: 'Expense' },
  { id: 'INCOME', label: 'Income' },
  { id: 'TRANSFER', label: 'Transfer' },
  { id: 'LOAN_RECEIVED', label: 'Loan' },
]

/**
 * Add / Edit Transaction modal (desktop centered dialog, mobile bottom sheet).
 * Supports EXPENSE, INCOME, TRANSFER (two-account), and LOAN_RECEIVED.
 */
export function TransactionForm({
  initial,
  accounts,
  categories: catalog = BUILT_IN_CATEGORIES,
  onClose,
  onSubmit,
}: TransactionFormProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const amountRef = useRef<HTMLInputElement>(null)
  const isEdit = !!initial

  const initialClassification: TransactionClassification = initial
    ? resolveTransactionClassification(initial)
    : 'EXPENSE'

  const [classification, setClassification] =
    useState<TransactionClassification>(initialClassification)
  const [amount, setAmount] = useState(initial ? String(initial.amount) : '')
  const [merchant, setMerchant] = useState(initial?.merchant ?? '')
  const [category, setCategory] = useState(
    () => initial?.category ?? getSelectableCategories(catalog, 'expense')[0]?.id ?? '',
  )
  const [accountId, setAccountId] = useState(initial?.accountId ?? accounts[0]?.id ?? '')
  const [fromAccountId, setFromAccountId] = useState(
    initial?.fromAccountId ?? accounts[0]?.id ?? '',
  )
  const [toAccountId, setToAccountId] = useState(
    initial?.toAccountId ?? accounts[1]?.id ?? '',
  )
  const [date, setDate] = useState(initial?.date ?? todayIso())
  const [description, setDescription] = useState(initial?.description ?? '')
  const [errors, setErrors] = useState<Errors>({})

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

  const selectableCategories = useMemo(() => {
    if (classification !== 'EXPENSE' && classification !== 'INCOME') return []
    const catType = classification === 'INCOME' ? 'income' : 'expense'
    const active = getSelectableCategories(catalog, catType).map((c) => ({
      id: c.id,
      name: c.name,
    }))
    if (initial && initial.category && initialClassification === classification) {
      if (!active.some((c) => c.id === initial.category)) {
        const resolved = resolveCategory(initial.category, catalog)
        const label = resolved.isArchived ? `${resolved.name} (Archived)` : resolved.name
        return [{ id: initial.category, name: label }, ...active]
      }
    }
    return active
  }, [catalog, classification, initial, initialClassification])

  function changeClassification(next: TransactionClassification) {
    setClassification(next)
    setErrors({})
    if (next === 'EXPENSE' || next === 'INCOME') {
      const nextList = getSelectableCategories(catalog, next === 'INCOME' ? 'income' : 'expense')
      setCategory(nextList[0]?.id ?? '')
    }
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

    if (classification === 'EXPENSE' || classification === 'INCOME') {
      if (!merchant.trim()) next.merchant = 'Enter a merchant or title'
      else if (merchant.trim().length > 60) next.merchant = 'Merchant must be 60 characters or fewer'

      if (!selectableCategories.some((c) => c.id === category)) {
        next.category = 'Choose a category'
      }

      if (accounts.length === 0) next.accountId = 'No accounts available'
      else if (!accountId || !accounts.some((a) => a.id === accountId)) {
        next.accountId = 'Choose an account'
      }
    } else if (classification === 'TRANSFER') {
      if (accounts.length < 2) {
        next.fromAccountId = 'At least two accounts are required for a transfer'
      } else {
        if (!fromAccountId || !accounts.some((a) => a.id === fromAccountId)) {
          next.fromAccountId = 'Choose a source account'
        }
        if (!toAccountId || !accounts.some((a) => a.id === toAccountId)) {
          next.toAccountId = 'Choose a destination account'
        } else if (toAccountId === fromAccountId) {
          next.toAccountId = 'Source and destination accounts must be different'
        }
      }
    } else if (classification === 'LOAN_RECEIVED') {
      if (!merchant.trim()) next.merchant = 'Enter a lender or source'
      else if (merchant.trim().length > 60) {
        next.merchant = 'Lender / source must be 60 characters or fewer'
      }

      if (accounts.length === 0) next.accountId = 'No accounts available'
      else if (!accountId || !accounts.some((a) => a.id === accountId)) {
        next.accountId = 'Choose a receiving account'
      }
    }

    if (!date) next.date = 'Choose a date'
    else if (isFutureIso(date)) next.date = 'Date cannot be in the future'

    return next
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const next = validate()
    setErrors(next)
    if (Object.keys(next).length > 0) return

    const roundedAmount = Math.round(Number(amount) * 100) / 100
    const trimmedDesc = description.trim() ? description.trim() : undefined

    if (classification === 'TRANSFER') {
      const fromAcc = accounts.find((a) => a.id === fromAccountId)
      const toAcc = accounts.find((a) => a.id === toAccountId)
      onSubmit({
        type: 'debit',
        classification: 'TRANSFER',
        amount: roundedAmount,
        merchant: `Transfer: ${fromAcc?.name ?? 'Account'} → ${toAcc?.name ?? 'Account'}`,
        fromAccountId,
        toAccountId,
        date,
        description: trimmedDesc,
      })
      return
    }

    if (classification === 'LOAN_RECEIVED') {
      onSubmit({
        type: 'credit',
        classification: 'LOAN_RECEIVED',
        amount: roundedAmount,
        merchant: merchant.trim(),
        accountId,
        date,
        description: trimmedDesc,
      })
      return
    }

    onSubmit({
      type: classification === 'INCOME' ? 'credit' : 'debit',
      classification,
      amount: roundedAmount,
      merchant: merchant.trim(),
      category,
      accountId,
      date,
      description: trimmedDesc,
    })
  }

  const isIncome = classification === 'INCOME'
  const isTransfer = classification === 'TRANSFER'
  const isLoan = classification === 'LOAN_RECEIVED'
  const amountError = errors.amount

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      <div aria-hidden="true" onClick={onClose} className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" />

      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="add-title"
        className="relative flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        <form onSubmit={handleSubmit} noValidate className="flex min-h-0 flex-1 flex-col">
          <div className="min-h-0 flex-1 overflow-y-auto p-6">
            <header className="flex items-start justify-between gap-4">
              <div>
                <h2 id="add-title" className="font-display text-lg font-medium tracking-tight text-foreground">
                  {isEdit ? 'Edit transaction' : 'Add transaction'}
                </h2>
                <p className="mt-0.5 text-sm text-muted">
                  Record an expense, income, transfer, or loan received
                </p>
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close transaction form"
                className="grid size-9 shrink-0 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
              >
                <X className="size-5" />
              </button>
            </header>

            {/* Classification switch */}
            <div
              role="tablist"
              aria-label="Transaction classification"
              className="mt-5 grid w-full grid-cols-4 rounded-xl border border-border bg-surface-2 p-1"
            >
              {CLASSIFICATION_TABS.map((opt) => {
                const active = classification === opt.id
                return (
                  <button
                    key={opt.id}
                    type="button"
                    role="tab"
                    aria-selected={active}
                    onClick={() => changeClassification(opt.id)}
                    className={`rounded-lg px-2 py-2 text-xs font-medium transition-colors sm:text-sm ${
                      active
                        ? opt.id === 'INCOME'
                          ? 'bg-pos/15 text-pos shadow-sm'
                          : opt.id === 'TRANSFER' || opt.id === 'LOAN_RECEIVED'
                            ? 'bg-info/15 text-info shadow-sm'
                            : 'bg-surface text-foreground shadow-sm'
                        : 'text-muted hover:text-foreground'
                    }`}
                  >
                    {opt.label}
                  </button>
                )
              })}
            </div>

            {/* Amount */}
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
                    isIncome ? 'text-pos' : ''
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

            {/* Merchant / Lender / Source (not shown for TRANSFER) */}
            {!isTransfer && (
              <div className="mt-4">
                <label htmlFor="merchant" className={labelCls}>
                  {isLoan ? 'Lender / Source' : 'Merchant / title'}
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
                  placeholder={isLoan ? 'e.g. HDFC Personal Loan, Friend' : 'e.g. Swiggy, Rent, Salary'}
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
            )}

            {/* Account selectors */}
            {isTransfer ? (
              <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="from-account" className={labelCls}>
                    From account
                  </label>
                  <select
                    id="from-account"
                    name="fromAccountId"
                    value={fromAccountId}
                    disabled={accounts.length === 0}
                    onChange={(e) => {
                      setFromAccountId(e.target.value)
                      if (errors.fromAccountId || errors.toAccountId) {
                        setErrors((s) => ({ ...s, fromAccountId: undefined, toAccountId: undefined }))
                      }
                    }}
                    aria-invalid={!!errors.fromAccountId}
                    aria-describedby={errors.fromAccountId ? 'from-account-error' : undefined}
                    className={`${inputCls} ${errors.fromAccountId ? 'border-neg' : ''}`}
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
                  {errors.fromAccountId && (
                    <p id="from-account-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                      {errors.fromAccountId}
                    </p>
                  )}
                </div>

                <div>
                  <label htmlFor="to-account" className={labelCls}>
                    To account
                  </label>
                  <select
                    id="to-account"
                    name="toAccountId"
                    value={toAccountId}
                    disabled={accounts.length < 2}
                    onChange={(e) => {
                      setToAccountId(e.target.value)
                      if (errors.toAccountId) setErrors((s) => ({ ...s, toAccountId: undefined }))
                    }}
                    aria-invalid={!!errors.toAccountId}
                    aria-describedby={errors.toAccountId ? 'to-account-error' : undefined}
                    className={`${inputCls} ${errors.toAccountId ? 'border-neg' : ''}`}
                  >
                    {accounts.length < 2 ? (
                      <option value="">Need another account</option>
                    ) : (
                      accounts.map((a) => (
                        <option key={a.id} value={a.id}>
                          {a.name}
                        </option>
                      ))
                    )}
                  </select>
                  {errors.toAccountId && (
                    <p id="to-account-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                      {errors.toAccountId}
                    </p>
                  )}
                </div>
              </div>
            ) : isLoan ? (
              <div className="mt-4">
                <label htmlFor="account" className={labelCls}>
                  Receiving account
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
            ) : (
              <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="category" className={labelCls}>
                    Category
                  </label>
                  <select
                    id="category"
                    name="category"
                    value={category}
                    disabled={selectableCategories.length === 0}
                    onChange={(e) => {
                      setCategory(e.target.value)
                      if (errors.category) setErrors((s) => ({ ...s, category: undefined }))
                    }}
                    aria-invalid={!!errors.category}
                    aria-describedby={errors.category ? 'category-error' : undefined}
                    className={`${inputCls} ${errors.category ? 'border-neg' : ''}`}
                  >
                    {selectableCategories.length === 0 ? (
                      <option value="">No categories available</option>
                    ) : (
                      selectableCategories.map((c) => (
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
            )}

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

            {/* Description */}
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
              {isEdit ? 'Save changes' : 'Add transaction'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
