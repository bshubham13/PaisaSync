import { useMemo, useState } from 'react'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../lib/categoryCatalog'
import type { MockTransaction } from '../dashboard/mockData'
import type { Account } from '../accounts/types'
import type { Category } from '../categories/types'
import { TransactionFilters, type FilterId } from './components/TransactionFilters'
import { SummaryMetrics } from './components/SummaryMetrics'
import { TransactionList } from './components/TransactionList'
import { TransactionDetails } from './components/TransactionDetails'
import { EmptyState } from './components/EmptyState'

/** Phase 3A/B/C — Transactions page: search, type filter, summary, grouped list, detail dialog. */
export function TransactionsPage({
  transactions,
  accounts,
  categories = BUILT_IN_CATEGORIES,
}: {
  /** Live transaction list (single source of truth, owned by AppShell). */
  transactions: MockTransaction[]
  /** Live account list (single source of truth, owned by AppShell). */
  accounts: Account[]
  /** Live category catalog (built-in + custom, owned by AppShell). */
  categories?: readonly Category[]
}) {
  const [query, setQuery] = useState('')
  const [filter, setFilter] = useState<FilterId>('all')
  const [selectedId, setSelectedId] = useState<string | null>(null)

  // Single source of truth for both the list and the summary metrics.
  const visible = useMemo(() => {
    const q = query.trim().toLowerCase()
    return transactions.filter((tx) => {
      if (filter === 'income' && tx.type !== 'credit') return false
      if (filter === 'expense' && tx.type !== 'debit') return false
      if (q) {
        const categoryName = resolveCategory(tx.category, categories).name
        const haystack = `${tx.merchant} ${categoryName} ${tx.description ?? ''}`.toLowerCase()
        if (!haystack.includes(q)) return false
      }
      return true
    })
      .slice()
      .sort((a, b) => b.date.localeCompare(a.date) || b.id.localeCompare(a.id))
  }, [categories, filter, query, transactions])

  let incomePaise = 0
  let expensesPaise = 0
  for (const t of visible) {
    const paise = Math.round(t.amount * 100)
    if (t.type === 'credit') incomePaise += paise
    else if (t.type === 'debit') expensesPaise += paise
  }
  const income = incomePaise / 100
  const expenses = expensesPaise / 100

  const clearFilters = () => {
    setQuery('')
    setFilter('all')
  }

  // The transaction currently shown in the detail dialog (kept mounted beneath it,
  // so opening/closing never disturbs the search/filter state).
  const selected = transactions.find((t) => t.id === selectedId) ?? null

  return (
    <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      <TransactionFilters
        query={query}
        onChangeQuery={setQuery}
        filter={filter}
        onChangeFilter={setFilter}
      />

      <SummaryMetrics count={visible.length} income={income} expenses={expenses} />

      {visible.length === 0 ? (
        <EmptyState onClear={clearFilters} />
      ) : (
        <TransactionList transactions={visible} categories={categories} onSelect={setSelectedId} />
      )}

      {selected && (
        <TransactionDetails
          tx={selected}
          accounts={accounts}
          categories={categories}
          onClose={() => setSelectedId(null)}
        />
      )}
    </div>
  )
}
