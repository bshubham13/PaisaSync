import { useMemo, useState } from 'react'
import { BUILT_IN_CATEGORIES, resolveCategory } from '../../lib/categoryCatalog'
import { resolveTransactionClassification, type MockTransaction } from '../dashboard/mockData'
import type { Account } from '../accounts/types'
import type { Category } from '../categories/types'
import { TransactionFilters, type FilterId } from './components/TransactionFilters'
import { SummaryMetrics } from './components/SummaryMetrics'
import { TransactionList } from './components/TransactionList'
import { TransactionDetails } from './components/TransactionDetails'
import { TransactionForm, type TransactionFormValues } from './components/TransactionForm'
import { EmptyState } from './components/EmptyState'

/** Transactions page: search, classification filter, paise summary, grouped list, detail/edit dialog. */
export function TransactionsPage({
  transactions,
  accounts,
  categories = BUILT_IN_CATEGORIES,
  onUpdateTransaction,
  onDeleteTransaction,
}: {
  /** Live transaction list (single source of truth, owned by AppShell). */
  transactions: MockTransaction[]
  /** Live account list (single source of truth, owned by AppShell). */
  accounts: Account[]
  /** Live category catalog (built-in + custom, owned by AppShell). */
  categories?: readonly Category[]
  onUpdateTransaction?: (id: string, values: TransactionFormValues) => void
  onDeleteTransaction?: (id: string) => void
}) {
  const [query, setQuery] = useState('')
  const [filter, setFilter] = useState<FilterId>('all')
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [editingTx, setEditingTx] = useState<MockTransaction | null>(null)

  const visible = useMemo(() => {
    const q = query.trim().toLowerCase()
    return transactions
      .filter((tx) => {
        const classification = resolveTransactionClassification(tx)
        if (filter === 'income' && classification !== 'INCOME') return false
        if (filter === 'expense' && classification !== 'EXPENSE') return false
        if (filter === 'transfer' && classification !== 'TRANSFER') return false

        if (q) {
          let extra = ''
          if (classification === 'TRANSFER') {
            const fromName = accounts.find((a) => a.id === tx.fromAccountId)?.name ?? ''
            const toName = accounts.find((a) => a.id === tx.toAccountId)?.name ?? ''
            extra = `Transfer ${fromName} ${toName}`
          } else if (classification === 'LOAN_RECEIVED') {
            extra = 'Loan received'
          } else {
            extra = resolveCategory(tx.category, categories).name
          }
          const haystack = `${tx.merchant} ${extra} ${tx.description ?? ''}`.toLowerCase()
          if (!haystack.includes(q)) return false
        }
        return true
      })
      .slice()
      .sort((a, b) => b.date.localeCompare(a.date) || b.id.localeCompare(a.id))
  }, [accounts, categories, filter, query, transactions])

  // Only INCOME and EXPENSE contribute to income/expense summary metrics.
  let incomePaise = 0
  let expensesPaise = 0
  for (const t of visible) {
    const classification = resolveTransactionClassification(t)
    const paise = Math.round(t.amount * 100)
    if (classification === 'INCOME') incomePaise += paise
    else if (classification === 'EXPENSE') expensesPaise += paise
  }
  const income = incomePaise / 100
  const expenses = expensesPaise / 100

  const clearFilters = () => {
    setQuery('')
    setFilter('all')
  }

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
          onEdit={
            onUpdateTransaction
              ? (tx) => {
                  setSelectedId(null)
                  setEditingTx(tx)
                }
              : undefined
          }
          onDelete={
            onDeleteTransaction
              ? (id) => {
                  setSelectedId(null)
                  onDeleteTransaction(id)
                }
              : undefined
          }
        />
      )}

      {editingTx && onUpdateTransaction && (
        <TransactionForm
          initial={editingTx}
          accounts={accounts}
          categories={categories}
          onClose={() => setEditingTx(null)}
          onSubmit={(values) => {
            onUpdateTransaction(editingTx.id, values)
            setEditingTx(null)
          }}
        />
      )}
    </div>
  )
}
