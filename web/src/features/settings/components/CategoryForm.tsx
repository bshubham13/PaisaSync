import { useEffect, useRef, useState, type FormEvent } from 'react'
import { X } from 'lucide-react'
import type { Category, CategoryType } from '../../categories/types'
import { validateCategoryName } from '../../../lib/categoryLifecycle'

const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select, textarea, [tabindex]:not([tabindex="-1"])'

export interface CategoryFormValues {
  name: string
  type: CategoryType
}

interface CategoryFormProps {
  initial?: Category
  defaultType: CategoryType
  categories: readonly Category[]
  onClose: () => void
  onSubmit: (values: CategoryFormValues) => void
}

const inputCls =
  'w-full rounded-xl border border-border bg-surface-2 px-3.5 py-2.5 text-sm text-foreground placeholder:text-faint focus:border-accent focus:outline-none'
const labelCls = 'mb-1.5 block text-xs font-medium uppercase tracking-wider text-faint'

/** Accessible Add/Rename Custom Category modal (desktop centered dialog, mobile bottom sheet). */
export function CategoryForm({
  initial,
  defaultType,
  categories,
  onClose,
  onSubmit,
}: CategoryFormProps) {
  const panelRef = useRef<HTMLDivElement>(null)
  const nameRef = useRef<HTMLInputElement>(null)
  const isEdit = !!initial

  const [name, setName] = useState(initial?.name ?? '')
  const [type, setType] = useState<CategoryType>(initial?.type ?? defaultType)
  const [nameError, setNameError] = useState<string | null>(null)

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

  function handleSubmit(e: FormEvent) {
    e.preventDefault()
    const effectiveType = initial ? initial.type : type
    const err = validateCategoryName(name, effectiveType, categories, initial?.id)
    setNameError(err)
    if (err) return

    onSubmit({
      name: name.trim(),
      type: effectiveType,
    })
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center sm:items-center sm:p-4">
      <div aria-hidden="true" onClick={onClose} className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" />

      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="category-form-title"
        className="relative flex max-h-[92vh] w-full max-w-md flex-col overflow-hidden rounded-t-2xl border border-border bg-surface shadow-2xl sm:rounded-2xl"
      >
        <form onSubmit={handleSubmit} noValidate className="flex min-h-0 flex-1 flex-col">
          <div className="min-h-0 flex-1 overflow-y-auto p-6">
            <header className="flex items-start justify-between gap-4">
              <div>
                <h2 id="category-form-title" className="font-display text-lg font-medium tracking-tight text-foreground">
                  {isEdit ? 'Rename category' : 'Add custom category'}
                </h2>
                <p className="mt-0.5 text-sm text-muted">
                  {isEdit
                    ? 'Category ID and historical records remain unchanged'
                    : 'Create a custom category for expenses or income'}
                </p>
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close category form"
                className="grid size-9 shrink-0 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
              >
                <X className="size-5" />
              </button>
            </header>

            {!isEdit && (
              <div className="mt-5">
                <span className={labelCls}>Category type</span>
                <div role="tablist" aria-label="Category type" className="inline-flex w-full rounded-xl border border-border bg-surface-2 p-1">
                  {(
                    [
                      { id: 'expense', label: 'Expense' },
                      { id: 'income', label: 'Income' },
                    ] as const
                  ).map((opt) => {
                    const active = type === opt.id
                    return (
                      <button
                        key={opt.id}
                        type="button"
                        role="tab"
                        aria-selected={active}
                        onClick={() => {
                          setType(opt.id)
                          if (nameError) setNameError(null)
                        }}
                        className={`flex-1 rounded-lg px-4 py-2 text-sm font-medium transition-colors ${
                          active
                            ? opt.id === 'income'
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
              </div>
            )}

            <div className="mt-4">
              <label htmlFor="category-name" className={labelCls}>
                Category name
              </label>
              <input
                ref={nameRef}
                id="category-name"
                name="name"
                type="text"
                value={name}
                onChange={(e) => {
                  setName(e.target.value)
                  if (nameError) setNameError(null)
                }}
                placeholder={type === 'income' ? 'e.g. Consulting, Dividends' : 'e.g. Pets, Home Repair'}
                aria-invalid={!!nameError}
                aria-describedby={nameError ? 'category-name-error' : undefined}
                className={`${inputCls} ${nameError ? 'border-neg' : ''}`}
              />
              {nameError && (
                <p id="category-name-error" role="alert" className="mt-1.5 text-xs font-medium text-neg">
                  {nameError}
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
              {isEdit ? 'Save name' : 'Add category'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
