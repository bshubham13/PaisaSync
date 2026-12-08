import { Search } from 'lucide-react'

export type FilterId = 'all' | 'income' | 'expense' | 'transfer'

const FILTERS: { id: FilterId; label: string }[] = [
  { id: 'all', label: 'All' },
  { id: 'income', label: 'Income' },
  { id: 'expense', label: 'Expense' },
  { id: 'transfer', label: 'Transfers' },
]

interface TransactionFiltersProps {
  query: string
  onChangeQuery: (q: string) => void
  filter: FilterId
  onChangeFilter: (f: FilterId) => void
}

/** Phase 3A — search box (merchant/description/category) + All/Income/Expense switch. */
export function TransactionFilters({
  query,
  onChangeQuery,
  filter,
  onChangeFilter,
}: TransactionFiltersProps) {
  return (
    <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
      {/* Search */}
      <label className="relative block w-full sm:max-w-xs">
        <Search
          className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-faint"
          aria-hidden="true"
        />
        <input
          type="search"
          value={query}
          onChange={(e) => onChangeQuery(e.target.value)}
          placeholder="Search by merchant or description"
          className="h-10 w-full rounded-xl border border-border bg-surface pl-9 pr-3 text-sm text-foreground placeholder:text-faint focus:border-accent focus:outline-none"
        />
      </label>

      {/* Filter switch */}
      <div
        role="tablist"
        aria-label="Transaction type"
        className="inline-flex w-full rounded-xl border border-border bg-surface-2 p-1 sm:w-auto"
      >
        {FILTERS.map((f) => {
          const active = filter === f.id
          return (
            <button
              key={f.id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => onChangeFilter(f.id)}
              className={`flex-1 rounded-lg px-4 py-2 text-sm font-medium transition-colors sm:flex-none ${
                active
                  ? 'bg-surface text-foreground shadow-sm'
                  : 'text-muted hover:text-foreground'
              }`}
            >
              {f.label}
            </button>
          )
        })}
      </div>
    </div>
  )
}
