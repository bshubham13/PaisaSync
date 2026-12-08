import {
  ArrowUpRight,
  Banknote,
  Landmark,
  PiggyBank,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import { formatINR } from '../../../lib/format'
import type { AccountType, AccountWithBalance } from '../../accounts/types'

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

/** Phase 2C/5 — compact accounts overview; balances synchronize with the hero total.
 *  Mobile: horizontally swipeable account cards. Desktop: compact vertical list. */
export function AccountsOverview({
  accounts,
  onViewAll,
}: {
  accounts: AccountWithBalance[]
  onViewAll?: () => void
}) {
  return (
    <div className="flex flex-col -m-1">
      {accounts.length === 0 ? (
        <p className="px-2 py-6 text-center text-sm text-faint">No accounts yet</p>
      ) : (
        <ul className="flex snap-x snap-mandatory gap-3 overflow-x-auto pb-1 sm:flex-col sm:gap-0 sm:overflow-visible sm:pb-0">
          {accounts.map((account) => {
            const meta = ACCOUNT_META[account.type]
            const Icon = meta.icon
            return (
              <li
                key={account.id}
                className="flex w-[10.5rem] shrink-0 snap-center flex-col gap-2 rounded-xl border border-border bg-surface-2/40 p-3.5 transition-colors hover:bg-surface-2 sm:w-auto sm:shrink sm:flex-row sm:items-center sm:gap-3.5 sm:rounded-xl sm:border-0 sm:bg-transparent sm:p-0 sm:px-2 sm:py-2.5"
              >
                <span
                  className={`grid size-9 shrink-0 place-items-center rounded-xl ${meta.accentClass}`}
                  aria-hidden="true"
                >
                  <Icon className="size-4" />
                </span>

                <span className="flex min-w-0 flex-col">
                  <span className="truncate text-sm font-medium text-foreground">{account.name}</span>
                  <span className="text-xs text-faint">{meta.label}</span>
                </span>

                <span className="shrink-0 text-sm font-semibold tabular-nums text-foreground sm:ml-auto">
                  {formatINR(account.balance)}
                </span>
              </li>
            )
          })}
        </ul>
      )}

      <button
        type="button"
        onClick={onViewAll}
        className="mt-1 inline-flex items-center justify-center gap-1.5 rounded-lg px-3 py-2 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
      >
        <ArrowUpRight className="size-3.5" aria-hidden="true" />
        View all accounts
      </button>
    </div>
  )
}
