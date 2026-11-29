import {
  ArrowUpRight,
  Banknote,
  Landmark,
  PiggyBank,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import { formatINR } from '../../../lib/format'
import {
  ACCOUNTS,
  type AccountType,
} from '../mockData'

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

/** Phase 2C — compact accounts overview, balances reconcile with the hero total. */
export function AccountsOverview() {
  return (
    <div className="flex flex-col -m-1">
      <ul className="flex flex-col">
        {ACCOUNTS.map((account) => {
          const meta = ACCOUNT_META[account.type]
          const Icon = meta.icon
          return (
            <li
              key={account.id}
              className="flex items-center gap-3.5 rounded-xl px-2 py-2.5 transition-colors hover:bg-surface-2 sm:px-2.5"
            >
              <span
                className={`grid size-9 shrink-0 place-items-center rounded-xl ${meta.accentClass}`}
                aria-hidden="true"
              >
                <Icon className="size-4" />
              </span>

              <span className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-sm font-medium text-foreground">{account.name}</span>
                <span className="text-xs text-faint">{meta.label}</span>
              </span>

              <span className="shrink-0 text-sm font-semibold tabular-nums text-foreground">
                {formatINR(account.balance)}
              </span>
            </li>
          )
        })}
      </ul>

      <button
        type="button"
        aria-disabled="true"
        onClick={() => {
          /* Intentional no-op — Accounts page lands in a later phase. */
        }}
        className="mt-1 inline-flex items-center justify-center gap-1.5 rounded-lg px-3 py-2 text-xs font-medium text-muted transition-colors hover:bg-surface-2 hover:text-foreground"
      >
        <ArrowUpRight className="size-3.5" aria-hidden="true" />
        View all accounts
      </button>
    </div>
  )
}
