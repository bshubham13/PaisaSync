import { useState } from 'react'
import { Banknote, Landmark, Pencil, PiggyBank, Plus, Trash2, Wallet, type LucideIcon } from 'lucide-react'
import { formatINR } from '../../lib/format'
import { sumAccountBalances } from '../../lib/accountBalance'
import type { AccountType, AccountWithBalance } from './types'
import { AccountForm, type AccountFormValues } from './components/AccountForm'
import { DeleteAccountDialog } from './components/DeleteAccountDialog'

interface AccountMeta {
  icon: LucideIcon
  accentClass: string
  label: string
}

const ACCOUNT_META: Record<AccountType, AccountMeta> = {
  bank: { icon: Landmark, accentClass: 'bg-info/10 text-info', label: 'Bank' },
  savings: { icon: PiggyBank, accentClass: 'bg-pos/10 text-pos', label: 'Savings' },
  wallet: { icon: Wallet, accentClass: 'bg-accent/10 text-accent', label: 'Wallet' },
  cash: { icon: Banknote, accentClass: 'bg-muted/15 text-muted', label: 'Cash' },
}

interface AccountsPageProps {
  accounts: AccountWithBalance[]
  onAddAccount: (values: AccountFormValues) => void
  onUpdateAccount: (id: string, values: AccountFormValues) => void
  onDeleteAccount: (id: string) => void
}

/** Phase 5 — Accounts management page with live derived balances and safe CRUD. */
export function AccountsPage({
  accounts,
  onAddAccount,
  onUpdateAccount,
  onDeleteAccount,
}: AccountsPageProps) {
  const [showAdd, setShowAdd] = useState(false)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [deletingId, setDeletingId] = useState<string | null>(null)

  const totalBalance = sumAccountBalances(accounts)
  const editingAccount = accounts.find((a) => a.id === editingId) ?? null
  const deletingAccount = accounts.find((a) => a.id === deletingId) ?? null

  const existingNamesForAdd = accounts.map((a) => a.name.trim().toLowerCase())
  const existingNamesForEdit = editingAccount
    ? accounts
        .filter((a) => a.id !== editingAccount.id)
        .map((a) => a.name.trim().toLowerCase())
    : []

  return (
    <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-6 sm:py-10">
      {/* Summary bar */}
      <section className="flex flex-col gap-4 rounded-2xl border border-border bg-surface p-6 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-faint">
            Total across {accounts.length} {accounts.length === 1 ? 'account' : 'accounts'}
          </p>
          <p className="mt-1 font-display text-3xl font-medium tracking-tight tabular-nums text-foreground sm:text-4xl">
            {formatINR(totalBalance)}
          </p>
        </div>
        <button
          type="button"
          onClick={() => setShowAdd(true)}
          className="inline-flex items-center justify-center gap-1.5 self-start rounded-xl bg-accent px-4 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent sm:self-auto"
        >
          <Plus className="size-4" aria-hidden="true" />
          Add account
        </button>
      </section>

      {/* Empty state or account cards */}
      {accounts.length === 0 ? (
        <section className="mt-6 flex flex-col items-center rounded-2xl border border-border bg-surface px-6 py-16 text-center">
          <span className="grid size-14 place-items-center rounded-2xl border border-border bg-surface-2 text-accent">
            <Wallet className="size-6" />
          </span>
          <h2 className="mt-5 font-display text-xl font-medium tracking-tight text-foreground">
            No accounts yet
          </h2>
          <p className="mt-2 max-w-md text-sm leading-relaxed text-muted">
            Add a bank account, savings account, wallet, or cash balance to track where your money lives.
          </p>
          <button
            type="button"
            onClick={() => setShowAdd(true)}
            className="mt-6 inline-flex items-center gap-1.5 rounded-xl bg-accent px-4 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            <Plus className="size-4" aria-hidden="true" />
            Add your first account
          </button>
        </section>
      ) : (
        <ul className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {accounts.map((account) => {
            const meta = ACCOUNT_META[account.type]
            const Icon = meta.icon
            return (
              <li
                key={account.id}
                className="flex flex-col justify-between rounded-2xl border border-border bg-surface p-5 transition-colors hover:border-border-strong"
              >
                <div>
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex min-w-0 items-center gap-3">
                      <span
                        className={`grid size-10 shrink-0 place-items-center rounded-xl ${meta.accentClass}`}
                        aria-hidden="true"
                      >
                        <Icon className="size-4" />
                      </span>
                      <div className="min-w-0">
                        <h3 className="truncate text-base font-medium text-foreground">
                          {account.name}
                        </h3>
                        <p className="text-xs text-faint">{meta.label}</p>
                      </div>
                    </div>
                  </div>

                  <p className="mt-5 font-display text-2xl font-medium tracking-tight tabular-nums text-foreground">
                    {formatINR(account.balance)}
                  </p>

                  <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-faint">
                    <span>Opening: {formatINR(account.openingBalance)}</span>
                    <span>·</span>
                    <span>
                      {account.transactionCount}{' '}
                      {account.transactionCount === 1 ? 'transaction' : 'transactions'}
                    </span>
                  </div>
                </div>

                <div className="mt-5 flex items-center gap-2 border-t border-border pt-4">
                  <button
                    type="button"
                    onClick={() => setEditingId(account.id)}
                    className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-lg border border-border px-3 py-1.5 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
                  >
                    <Pencil className="size-3.5" aria-hidden="true" />
                    Edit
                  </button>
                  <button
                    type="button"
                    onClick={() => setDeletingId(account.id)}
                    aria-label={`Delete ${account.name}`}
                    className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-border px-3 py-1.5 text-xs font-medium text-muted transition-colors hover:border-neg/40 hover:bg-neg/10 hover:text-neg focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
                  >
                    <Trash2 className="size-3.5" aria-hidden="true" />
                    Delete
                  </button>
                </div>
              </li>
            )
          })}
        </ul>
      )}

      {showAdd && (
        <AccountForm
          existingNames={existingNamesForAdd}
          onClose={() => setShowAdd(false)}
          onSubmit={(values) => {
            onAddAccount(values)
            setShowAdd(false)
          }}
        />
      )}

      {editingAccount && (
        <AccountForm
          initial={editingAccount}
          existingNames={existingNamesForEdit}
          onClose={() => setEditingId(null)}
          onSubmit={(values) => {
            onUpdateAccount(editingAccount.id, values)
            setEditingId(null)
          }}
        />
      )}

      {deletingAccount && (
        <DeleteAccountDialog
          account={deletingAccount}
          onClose={() => setDeletingId(null)}
          onConfirm={(id) => {
            onDeleteAccount(id)
            setDeletingId(null)
          }}
        />
      )}
    </div>
  )
}
