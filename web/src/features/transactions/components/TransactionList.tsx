import { formatDayGroup, isoDayKey } from '../../../lib/format'
import type { MockTransaction } from '../../dashboard/mockData'
import { TransactionRow } from './TransactionRow'

interface TransactionListProps {
  transactions: MockTransaction[]
  onSelect: (id: string) => void
}

/** Groups already-sorted (newest-first) transactions into date groups with headers. */
export function TransactionList({ transactions, onSelect }: TransactionListProps) {
  const groups: { key: string; label: string; items: MockTransaction[] }[] = []

  for (const tx of transactions) {
    const key = isoDayKey(tx.date)
    const last = groups[groups.length - 1]
    if (last && last.key === key) {
      last.items.push(tx)
    } else {
      groups.push({ key, label: formatDayGroup(tx.date), items: [tx] })
    }
  }

  return (
    <div className="mt-6 flex flex-col gap-6">
      {groups.map((group) => (
        <section key={group.key} aria-label={group.label}>
          <h3 className="mb-1.5 px-2 text-xs font-semibold uppercase tracking-wider text-faint">
            {group.label}
          </h3>
          <ul className="flex flex-col">
            {group.items.map((tx) => (
              <TransactionRow key={tx.id} tx={tx} onSelect={onSelect} />
            ))}
          </ul>
        </section>
      ))}
    </div>
  )
}
