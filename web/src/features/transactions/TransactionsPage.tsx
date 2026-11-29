import { useMemo, useState } from 'react'
import { TRANSACTIONS } from './transactionsMock'
import { TransactionFilters, type FilterId } from './components/TransactionFilters'
import { SummaryMetrics } from './components/SummaryMetrics'
import { TransactionList } from './components/TransactionList'
import { EmptyState } from './components/EmptyState'

/** Phase 3A — Transactions page: search, type filter, summary, grouped list. */
export function TransactionsPage() {
  const [query, setQuery] = useState('')
  const [filter, setFilter] = useState<FilterId>('all')

  // Single source of truth for both the list and the summary metrics.
  const visible = useMemo(() => {
    const q = query.trim().toLowerCase()
    return TRANSACTIONS.filter((tx) => {
      if (filter === 'income' && tx.type !== 'credit') return false
      if (filter === 'expense' && tx.type !== 'debit') return false
      if (q) {
        const haystack = `${tx.merchant} ${tx.category} ${tx.description ?? ''}`.toLowerCase()
        if (!haystack.includes(q)) return false
      }
      return true
    })
      .slice()
      .sort((a, b) => b.date.localeCompare(a.date))
  }, [filter, query])

  const income = visible
    .filter((t) => t.type === 'credit')
    .reduce((sum, t) => sum + t.amount, 0)
  const expenses = visible
    .filter((t) => t.type === 'debit')
    .reduce((sum, t) => sum + t.amount, 0)

  const clearFilters = () => {
    setQuery('')
    setFilter('all')
  }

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
        <TransactionList transactions={visible} />
      )}
    </div>
  )
}
