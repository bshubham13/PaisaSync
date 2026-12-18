import type { Account, AccountWithBalance } from '../features/accounts/types'
import { resolveTransactionClassification, type MockTransaction } from '../features/dashboard/mockData'
import { TRANSACTIONS } from '../features/transactions/transactionsMock'

const BASELINE_TX_IDS: ReadonlySet<string> = new Set(TRANSACTIONS.map((tx) => tx.id))

/**
 * Returns the next sequential `a-N` id, following the existing mock convention
 * (`a-1`..`a-6` -> `a-7`). Scans existing accounts for the highest numeric suffix
 * and skips any already-taken id so collisions are impossible.
 */
export function nextAccountId(existing: Pick<Account, 'id'>[]): string {
  let max = 0
  let sawPrefixed = false

  for (const acc of existing) {
    const match = /^a-(\d+)$/.exec(acc.id)
    if (!match) continue
    sawPrefixed = true
    const n = parseInt(match[1], 10)
    if (n > max) max = n
  }

  if (sawPrefixed) {
    let candidate = max
    const taken = new Set(existing.map((acc) => acc.id))
    do {
      candidate += 1
    } while (taken.has(`a-${candidate}`))
    return `a-${candidate}`
  }

  return `a-${Date.now().toString(36)}`
}

/**
 * Derives account-wise balances using integer paise arithmetic to preserve
 * exact decimal INR precision without floating-point drift.
 *
 * Baseline mock transactions are treated as historical/demo records and are
 * excluded from balance calculations, while still counted in `transactionCount`
 * so accounts with linked history cannot be deleted unsafely.
 */
export function deriveAccountBalances(
  accounts: Account[],
  transactions: MockTransaction[],
  baselineTransactionIds: ReadonlySet<string> = BASELINE_TX_IDS,
): AccountWithBalance[] {
  const totalCountByAccount = new Map<string, number>()
  const userCountByAccount = new Map<string, number>()
  const userNetPaiseByAccount = new Map<string, number>()

  for (const tx of transactions) {
    const classification = resolveTransactionClassification(tx)
    const isBaseline = baselineTransactionIds.has(tx.id)

    if (classification === 'TRANSFER') {
      if (tx.fromAccountId) {
        totalCountByAccount.set(tx.fromAccountId, (totalCountByAccount.get(tx.fromAccountId) ?? 0) + 1)
      }
      if (tx.toAccountId) {
        totalCountByAccount.set(tx.toAccountId, (totalCountByAccount.get(tx.toAccountId) ?? 0) + 1)
      }
      if (isBaseline) continue

      const paise = Math.round(tx.amount * 100)
      if (tx.fromAccountId) {
        userCountByAccount.set(tx.fromAccountId, (userCountByAccount.get(tx.fromAccountId) ?? 0) + 1)
        userNetPaiseByAccount.set(
          tx.fromAccountId,
          (userNetPaiseByAccount.get(tx.fromAccountId) ?? 0) - paise,
        )
      }
      if (tx.toAccountId) {
        userCountByAccount.set(tx.toAccountId, (userCountByAccount.get(tx.toAccountId) ?? 0) + 1)
        userNetPaiseByAccount.set(
          tx.toAccountId,
          (userNetPaiseByAccount.get(tx.toAccountId) ?? 0) + paise,
        )
      }
      continue
    }

    if (!tx.accountId) continue

    totalCountByAccount.set(tx.accountId, (totalCountByAccount.get(tx.accountId) ?? 0) + 1)

    if (isBaseline) continue

    userCountByAccount.set(tx.accountId, (userCountByAccount.get(tx.accountId) ?? 0) + 1)
    const paise = Math.round(tx.amount * 100)
    const delta =
      classification === 'INCOME' || classification === 'LOAN_RECEIVED' ? paise : -paise
    userNetPaiseByAccount.set(tx.accountId, (userNetPaiseByAccount.get(tx.accountId) ?? 0) + delta)
  }

  return accounts.map((acc) => {
    const openingPaise = Math.round(acc.openingBalance * 100)
    const netPaise = userNetPaiseByAccount.get(acc.id) ?? 0
    return {
      ...acc,
      balance: (openingPaise + netPaise) / 100,
      transactionCount: totalCountByAccount.get(acc.id) ?? 0,
      userTransactionCount: userCountByAccount.get(acc.id) ?? 0,
    }
  })
}

/** Sums derived account balances in integer paise to avoid floating-point drift. */
export function sumAccountBalances(accounts: Pick<AccountWithBalance, 'balance'>[]): number {
  let totalPaise = 0
  for (const acc of accounts) {
    totalPaise += Math.round(acc.balance * 100)
  }
  return totalPaise / 100
}
