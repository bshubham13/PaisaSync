import type { Account, AccountType } from '../features/accounts/types'
import { ACCOUNTS } from '../features/dashboard/mockData'
import { nextAccountId } from './accountBalance'

const STORAGE_KEY = 'paisasync.accounts.v1'
const STORAGE_VERSION = 1

interface StoredAccountsPayloadV1 {
  version: number
  accounts: unknown[]
}

/**
 * Storage contract for accounts.
 * Designed so the localStorage implementation can be swapped for a REST API
 * client (Spring Boot + MySQL) without changing AppShell or feature pages.
 */
export interface AccountStorage {
  /** Load persisted accounts, or seeded defaults when no valid store exists. */
  loadAll(): Account[]
  /** Persist the full active account list; returns true if saved cleanly. */
  saveAll(accounts: Account[]): boolean
  /** Remove persisted accounts from storage. */
  clear(): boolean
}

const VALID_ACCOUNT_TYPES = new Set<AccountType>(['bank', 'savings', 'wallet', 'cash'])

function isValidAccountType(value: unknown): value is AccountType {
  return typeof value === 'string' && VALID_ACCOUNT_TYPES.has(value as AccountType)
}

function isNonEmptyString(value: unknown): value is string {
  return typeof value === 'string' && value.trim().length > 0
}

function isValidAccount(value: unknown): value is Account {
  if (typeof value !== 'object' || value === null) return false
  const rec = value as Record<string, unknown>

  if (!isNonEmptyString(rec.id)) return false
  if (!isNonEmptyString(rec.name)) return false
  if (!isValidAccountType(rec.type)) return false
  if (
    typeof rec.openingBalance !== 'number' ||
    !Number.isFinite(rec.openingBalance) ||
    rec.openingBalance < 0
  ) {
    return false
  }

  return true
}

function normalizeAccount(acc: Account): Account {
  return {
    id: acc.id,
    name: acc.name.trim(),
    type: acc.type,
    // Preserve exact decimal INR opening balance with no rounding.
    openingBalance: acc.openingBalance,
  }
}

export function getSeededAccounts(): Account[] {
  return ACCOUNTS.map((acc) => ({
    id: acc.id,
    name: acc.name,
    type: acc.type,
    openingBalance: acc.balance,
  }))
}

function extractRawItems(parsed: unknown): { items: unknown[]; needsRewrite: boolean; validPayload: boolean } {
  if (Array.isArray(parsed)) {
    return { items: parsed, needsRewrite: true, validPayload: true }
  }
  if (typeof parsed === 'object' && parsed !== null) {
    const obj = parsed as Partial<StoredAccountsPayloadV1>
    if (obj.version === STORAGE_VERSION && Array.isArray(obj.accounts)) {
      return { items: obj.accounts, needsRewrite: false, validPayload: true }
    }
  }
  return { items: [], needsRewrite: false, validPayload: false }
}

function writeAccounts(accounts: Account[]): boolean {
  try {
    const payload: StoredAccountsPayloadV1 = {
      version: STORAGE_VERSION,
      accounts,
    }
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload))
    return true
  } catch {
    return false
  }
}

export const localStorageAccountStorage: AccountStorage = {
  loadAll(): Account[] {
    let raw: string | null = null
    try {
      raw = window.localStorage.getItem(STORAGE_KEY)
    } catch {
      return getSeededAccounts()
    }

    if (!raw) return getSeededAccounts()

    let parsed: unknown
    try {
      parsed = JSON.parse(raw)
    } catch {
      return getSeededAccounts()
    }

    const { items, needsRewrite, validPayload } = extractRawItems(parsed)
    if (!validPayload) return getSeededAccounts()

    let dirty = needsRewrite
    const usedIds = new Set<string>()
    const accounts: Account[] = []

    for (const item of items) {
      if (!isValidAccount(item)) {
        dirty = true
        continue
      }

      const normalized = normalizeAccount(item)
      let id = normalized.id
      if (usedIds.has(id)) {
        id = nextAccountId(accounts)
        dirty = true
      }

      const resolved: Account = id === normalized.id ? normalized : { ...normalized, id }
      usedIds.add(id)
      accounts.push(resolved)
    }

    if (dirty && accounts.length > 0) {
      writeAccounts(accounts)
    }

    return accounts
  },

  saveAll(accounts: Account[]): boolean {
    return writeAccounts(accounts.map(normalizeAccount))
  },

  clear(): boolean {
    try {
      window.localStorage.removeItem(STORAGE_KEY)
      return true
    } catch {
      return false
    }
  },
}
