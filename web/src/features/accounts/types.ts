import type { AccountType } from '../dashboard/mockData'

export type { AccountType }

/** Persisted account entity. Balance is derived from openingBalance + user transactions. */
export interface Account {
  id: string
  name: string
  type: AccountType
  openingBalance: number
}

/** Account enriched with derived balance and linked-transaction counts for UI display. */
export interface AccountWithBalance extends Account {
  balance: number
  /** Total linked transactions (baseline mock + user-added); used for safe-deletion checks. */
  transactionCount: number
  /** User-added transactions included in the derived balance. */
  userTransactionCount: number
}
