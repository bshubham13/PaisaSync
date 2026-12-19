import { useMemo, useState } from 'react'
import { Archive, ArchiveRestore, Pencil, Plus, Trash2 } from 'lucide-react'
import { categoryIcon } from '../../lib/categoryMeta'
import { isCategoryInUse } from '../../lib/categoryLifecycle'
import type { Budget } from '../budgets/types'
import type { Category, CategoryType } from '../categories/types'
import type { MockTransaction } from '../dashboard/mockData'
import { CategoryForm, type CategoryFormValues } from './components/CategoryForm'
import { CategoryActionDialog } from './components/CategoryActionDialog'

interface SettingsPageProps {
  categories: Category[]
  transactions: MockTransaction[]
  budgets: Budget[]
  onAddCategory: (values: CategoryFormValues) => void
  onRenameCategory: (id: string, name: string) => void
  onArchiveCategory: (id: string) => void
  onRestoreCategory: (id: string) => void
  onDeleteCategory: (id: string) => void
}

/** Phase 8.5 — Settings page featuring Category Management (built-in + custom lifecycle). */
export function SettingsPage({
  categories,
  transactions,
  budgets,
  onAddCategory,
  onRenameCategory,
  onArchiveCategory,
  onRestoreCategory,
  onDeleteCategory,
}: SettingsPageProps) {
  const [activeType, setActiveType] = useState<CategoryType>('expense')
  const [showArchived, setShowArchived] = useState(true)
  const [showAdd, setShowAdd] = useState(false)
  const [renamingId, setRenamingId] = useState<string | null>(null)
  const [actionTarget, setActionTarget] = useState<{
    category: Category
    mode: 'delete' | 'archive'
  } | null>(null)

  const filtered = useMemo(
    () =>
      categories.filter(
        (c) => c.type === activeType && (showArchived || !c.isArchived),
      ),
    [categories, activeType, showArchived],
  )

  const activeCategories = filtered.filter((c) => !c.isArchived)
  const archivedCategories = filtered.filter((c) => c.isArchived)
  const renamingCategory = categories.find((c) => c.id === renamingId && !c.isBuiltIn) ?? null

  return (
    <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      <section className="rounded-2xl border border-border bg-surface p-5 sm:p-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="font-display text-xl font-medium tracking-tight text-foreground">
              Category Management
            </h2>
            <p className="mt-0.5 text-sm text-muted">
              View built-in categories and manage your custom expense and income categories
            </p>
          </div>
          <button
            type="button"
            onClick={() => setShowAdd(true)}
            className="inline-flex items-center justify-center gap-1.5 self-start rounded-xl bg-accent px-4 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent sm:self-auto"
          >
            <Plus className="size-4" aria-hidden="true" />
            Add category
          </button>
        </div>

        {/* Type tabs & archive visibility toggle */}
        <div className="mt-6 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div
            role="tablist"
            aria-label="Category type filter"
            className="inline-flex self-start rounded-xl border border-border bg-surface-2 p-1"
          >
            {(
              [
                { id: 'expense', label: 'Expense' },
                { id: 'income', label: 'Income' },
              ] as const
            ).map((opt) => {
              const active = activeType === opt.id
              return (
                <button
                  key={opt.id}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setActiveType(opt.id)}
                  className={`rounded-lg px-4 py-1.5 text-xs font-medium transition-colors ${
                    active ? 'bg-surface text-foreground shadow-sm' : 'text-muted hover:text-foreground'
                  }`}
                >
                  {opt.label}
                </button>
              )
            })}
          </div>

          <label className="inline-flex cursor-pointer items-center gap-2 text-xs text-muted">
            <input
              type="checkbox"
              checked={showArchived}
              onChange={(e) => setShowArchived(e.target.checked)}
              className="size-4 rounded border-border accent-accent"
            />
            Show archived categories
          </label>
        </div>

        {/* Active categories */}
        <div className="mt-6">
          <h3 className="text-xs font-semibold uppercase tracking-wider text-faint">
            Active ({activeCategories.length})
          </h3>
          <ul className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {activeCategories.map((cat) => {
              const Icon = categoryIcon(cat.iconKey)
              const inUse =
                !cat.isBuiltIn && (cat.inUse ?? isCategoryInUse(cat.id, transactions, budgets))

              return (
                <li
                  key={cat.id}
                  className="flex min-w-0 items-center justify-between gap-3 rounded-xl border border-border bg-surface-2/40 p-3.5"
                >
                  <div className="flex min-w-0 flex-1 items-center gap-3">
                    <span
                      className={`grid size-9 shrink-0 place-items-center rounded-xl ${cat.accentClass}`}
                      aria-hidden="true"
                    >
                      <Icon className="size-4" />
                    </span>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-foreground">{cat.name}</p>
                      <span className="text-[11px] text-faint">
                        {cat.isBuiltIn ? 'Built-in' : inUse ? 'Custom · In use' : 'Custom'}
                      </span>
                    </div>
                  </div>

                  {!cat.isBuiltIn && (
                    <div className="flex shrink-0 items-center gap-1">
                      <button
                        type="button"
                        onClick={() => setRenamingId(cat.id)}
                        aria-label={`Rename ${cat.name}`}
                        className="grid size-8 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
                      >
                        <Pencil className="size-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          setActionTarget({
                            category: cat,
                            mode: inUse ? 'archive' : 'delete',
                          })
                        }
                        aria-label={inUse ? `Archive ${cat.name}` : `Delete ${cat.name}`}
                        className={`grid size-8 place-items-center rounded-lg text-muted transition-colors focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent ${
                          inUse
                            ? 'hover:bg-warn/10 hover:text-warn'
                            : 'hover:bg-neg/10 hover:text-neg'
                        }`}
                      >
                        {inUse ? <Archive className="size-3.5" /> : <Trash2 className="size-3.5" />}
                      </button>
                    </div>
                  )}
                </li>
              )
            })}
          </ul>
        </div>

        {/* Archived custom categories */}
        {showArchived && archivedCategories.length > 0 && (
          <div className="mt-8 border-t border-border pt-6">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-faint">
              Archived ({archivedCategories.length})
            </h3>
            <ul className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
              {archivedCategories.map((cat) => {
                const Icon = categoryIcon(cat.iconKey)
                return (
                  <li
                    key={cat.id}
                    className="flex min-w-0 items-center justify-between gap-3 rounded-xl border border-border bg-surface-2/20 p-3.5 opacity-80"
                  >
                    <div className="flex min-w-0 flex-1 items-center gap-3">
                      <span
                        className={`grid size-9 shrink-0 place-items-center rounded-xl ${cat.accentClass}`}
                        aria-hidden="true"
                      >
                        <Icon className="size-4" />
                      </span>
                      <div className="min-w-0">
                        <p className="truncate text-sm font-medium text-foreground">{cat.name}</p>
                        <span className="text-[11px] text-faint">Archived · Custom</span>
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={() => onRestoreCategory(cat.id)}
                      aria-label={`Restore ${cat.name}`}
                      className="inline-flex shrink-0 items-center gap-1 rounded-lg border border-border px-2.5 py-1 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
                    >
                      <ArchiveRestore className="size-3.5" aria-hidden="true" />
                      Restore
                    </button>
                  </li>
                )
              })}
            </ul>
          </div>
        )}
      </section>

      {showAdd && (
        <CategoryForm
          defaultType={activeType}
          categories={categories}
          onClose={() => setShowAdd(false)}
          onSubmit={(values) => {
            onAddCategory(values)
            setActiveType(values.type)
            setShowAdd(false)
          }}
        />
      )}

      {renamingCategory && (
        <CategoryForm
          initial={renamingCategory}
          defaultType={renamingCategory.type}
          categories={categories}
          onClose={() => setRenamingId(null)}
          onSubmit={(values) => {
            onRenameCategory(renamingCategory.id, values.name)
            setRenamingId(null)
          }}
        />
      )}

      {actionTarget && (
        <CategoryActionDialog
          category={actionTarget.category}
          mode={actionTarget.mode}
          onClose={() => setActionTarget(null)}
          onConfirm={(id) => {
            if (actionTarget.mode === 'archive') onArchiveCategory(id)
            else onDeleteCategory(id)
            setActionTarget(null)
          }}
        />
      )}
    </div>
  )
}
