import { useEffect, useRef, useState, type FormEvent } from 'react'
import { X } from 'lucide-react'
import type { Account, AccountType } from '../types'

const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

export interface AccountFormValues {
  name: string
  type: AccountType
  openingBalance: number
}

interface AccountFormProps {
  initial?: Account
  /** Lowercase trimmed names of other accounts to prevent duplicates. */
  existingNames: string[]
  onClose: () => void
  onSubmit: (values: AccountFormValues) => void
}

const ACCOUNT_TYPES: { id: AccountType; label: string }[] = [
  { id: 'bank', label: 'Bank' },
  { id: 'savings', label: 'Savings' },
  { id: 'wallet', label: 'Wallet' },
  { id: 'cash', label: 'Cash' },
]

const MAX_OPENING_BALANCE = 100_000_000

type Errors = Partial<Record<'name' | 'type' | 'openingBalance', string>>

const inputCls =
  'w-full rounded-xl border border-border bg-surface-2 px-3.5 py-2.5 text-sm text-foreground placeholder:text-faint focus:border-accent focus:outline-none'
const labelCls = 'mb-1.5 block text-xs font-medium uppercase tracking-wider text-faint'

/**
 * Accessible Add/Edit Account modal (desktop centered dialog, mobile bottom sheet).
 * Reuses the Quiet Money dialog pattern with scroll lock, focus restore, and Tab trap.
 */
export function AccountForm({ initial, existingNames, onClose, onSubmit }: AccountFormProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const nameRef = useRef<HTMLInputElement>(null)
  const isEdit = !!initial

  const [name, setName] = useState(initial?.name ?? '')
  const [type, setType] = useState<AccountType>(initial?.type ?? 'bank')
  const [openingBalance, setOpeningBalance] = useState(
    initial !== undefined ? String(initial.openingBalance) : '0',
  )
  const [errors, setErrors] = useState<Errors>({})

  useEffect(() => {
    const prevOverflow = document.body.style.overflow
    const prevPaddingRight = document.body.style.paddingRight
    const scrollbarWidth = window.innerWidth - document.documentElement.clientWidth
    document.body.style.overflow = 'hidden'
    if (scrollbarWidth > 0) document.body.style.paddingRight = `${scrollbarWidth}px`

    const previouslyFocused = document.activeElement as HTMLElement | null
    const raf = requestAnimationFrame(() => nameRef.current?.focus())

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
    const trimmedName = name.trim()

    if (!trimmedName) {
      next.name = 'Enter an account name'
    } else if (trimmedName.length > 40) {
      next.name = 'Account name must be 40 characters or fewer'
    } else if (existingNames.includes(trimmedName.toLowerCase())) {
      next.name = 'An account with this name already exists'
    }

    if (!ACCOUNT_TYPES.some((t) => t.id === type)) {
      next.type = 'Choose an account type'
    }

    const rawBal = openingBalance.trim()
    const parsedBal = Number(rawBal)
    if (rawBal === '' || !Number.isFinite(parsedBal) || parsedBal < 0) {
      next.openingBalance = 'Enter an opening balance of 0 or more'
    } else if (!/^\d{1,9}(\.\d{1,2})?$/.test(rawBal)) {
      next.openingBalance = 'Use a number with up to 2 decimal places'
    } else if (parsedBal > MAX_OPENING_BALANCE) {
      next.openingBalance = 'Opening balance cannot exceed ₹10,00,00,000'
    }

    return next
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const next = validate()
    setErrors(next)
    if (Object.keys(next).length > 0) return

    onSubmit({
      name: name.trim(),
      type,
      openingBalance: Number(openingBalance.trim()),
    })
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      <div aria-hidden="true" onClick={onClose} className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" />

      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="account-form-title"
        className="relative flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        <form onSubmit={handleSubmit} noValidate className="flex min-h-0 flex-1 flex-col">
          <div className="min-h-0 flex-1 overflow-y-auto p-6">
            <header className="flex items-start justify-between gap-4">
              <div>
                <h2 id="account-form-title" className="font-display text-lg font-medium tracking-tight text-foreground">
                  {isEdit ? 'Edit account' : 'Add account'}
                </h2>
                <p className="mt-0.5 text-sm text-muted">
                  {isEdit ? 'Update account details or opening balance' : 'Create a new account to track balances'}
                </p>
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close account form"
                className="grid size-9 shrink-0 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
              >
                <X className="size-5" />
              </button>
            </header>

            <div className="mt-5">
              <label htmlFor="account-name" className={labelCls}>
                Account name
              </label>
              <input
                ref={nameRef}
                id="account-name"
                name="name"
                type="text"
                value={name}
                onChange={(e) => {
                  setName(e.target.value)
                  if (errors.name) setErrors((s) => ({ ...s, name: undefined }))
                }}
                placeholder="e.g. HDFC Savings, Travel Wallet"
                aria-invalid={!!errors.name}
                aria-describedby={errors.name ? 'account-name-error' : undefined}
                className={`${inputCls} ${errors.name ? 'border-neg' : ''}`}
              />
              {errors.name && (
                <p id="account-name-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.name}
                </p>
              )}
            </div>

            <div className="mt-4">
              <label htmlFor="account-type" className={labelCls}>
                Account type
              </label>
              <select
                id="account-type"
                name="type"
                value={type}
                onChange={(e) => {
                  setType(e.target.value as AccountType)
                  if (errors.type) setErrors((s) => ({ ...s, type: undefined }))
                }}
                aria-invalid={!!errors.type}
                aria-describedby={errors.type ? 'account-type-error' : undefined}
                className={`${inputCls} ${errors.type ? 'border-neg' : ''}`}
              >
                {ACCOUNT_TYPES.map((opt) => (
                  <option key={opt.id} value={opt.id}>
                    {opt.label}
                  </option>
                ))}
              </select>
              {errors.type && (
                <p id="account-type-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.type}
                </p>
              )}
            </div>

            <div className="mt-4">
              <label htmlFor="opening-balance" className={labelCls}>
                Opening balance
              </label>
              <div
                className={`flex items-center rounded-xl border bg-surface-2 px-3.5 focus-within:border-accent ${
                  errors.openingBalance ? 'border-neg' : 'border-border'
                }`}
              >
                <span aria-hidden="true" className="text-lg font-medium tabular-nums text-faint">
                  ₹
                </span>
                <input
                  id="opening-balance"
                  name="openingBalance"
                  type="text"
                  inputMode="decimal"
                  autoComplete="off"
                  value={openingBalance}
                  onChange={(e) => {
                    setOpeningBalance(e.target.value)
                    if (errors.openingBalance) setErrors((s) => ({ ...s, openingBalance: undefined }))
                  }}
                  placeholder="0"
                  aria-invalid={!!errors.openingBalance}
                  aria-describedby={errors.openingBalance ? 'opening-balance-error' : undefined}
                  className="w-full bg-transparent px-2 py-2.5 font-display text-xl font-medium tracking-tight tabular-nums text-foreground placeholder:text-faint focus:outline-none"
                />
                <span aria-hidden="true" className="text-sm text-faint">
                  INR
                </span>
              </div>
              {errors.openingBalance ? (
                <p id="opening-balance-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {errors.openingBalance}
                </p>
              ) : (
                <p className="mt-1.5 text-xs text-faint">
                  Current balance is derived from opening balance plus user-added transactions.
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
              {isEdit ? 'Save changes' : 'Add account'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
