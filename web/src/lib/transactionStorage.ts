import type {
  MockTransaction,
  TransactionClassification,
  TransactionType,
} from '../features/dashboard/mockData'
import { TRANSACTIONS } from '../features/transactions/transactionsMock'
import { nextTransactionId } from './transactionIds'

const STORAGE_KEY = 'paisasync.transactions.v1'
const STORAGE_VERSION = 2

interface StoredPayloadV1 {
  version: number
  transactions: unknown[]
}

/**
 * Storage contract for transactions.
 * Designed so the localStorage implementation can be swapped for a REST API
 * client (Spring Boot + MySQL) without changing AppShell or feature pages.
 */
export interface TransactionStorage {
  /** Load all transactions (user-persisted + baseline mock), deduplicated. */
  loadAll(): MockTransaction[]
  /** Persist the current transaction list; returns true if saved cleanly. */
  saveAll(transactions: MockTransaction[]): boolean
  /** Remove persisted user transactions from storage. */
  clear(): boolean
}

const ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/

const VALID_CLASSIFICATIONS = new Set<TransactionClassification>([
  'EXPENSE',
  'INCOME',
  'TRANSFER',
  'LOAN_RECEIVED',
])

function isValidType(value: unknown): value is TransactionType {
  return value === 'credit' || value === 'debit'
}

function isValidClassification(value: unknown): value is TransactionClassification {
  return typeof value === 'string' && VALID_CLASSIFICATIONS.has(value as TransactionClassification)
}

function isNonEmptyString(value: unknown): value is string {
  return typeof value === 'string' && value.trim().length > 0
}

function isValidTransaction(value: unknown): value is MockTransaction {
  if (typeof value !== 'object' || value === null) return false
  const rec = value as Record<string, unknown>

  if (!isNonEmptyString(rec.id)) return false
  if (!isNonEmptyString(rec.merchant)) return false
  if (typeof rec.date !== 'string' || !ISO_DATE_RE.test(rec.date)) return false
  if (!isValidType(rec.type)) return false
  if (typeof rec.amount !== 'number' || !Number.isFinite(rec.amount) || rec.amount <= 0) {
    return false
  }
  if (rec.classification !== undefined && !isValidClassification(rec.classification)) {
    return false
  }
  if (rec.category !== undefined && typeof rec.category !== 'string') return false
  if (rec.accountId !== undefined && typeof rec.accountId !== 'string') return false
  if (rec.fromAccountId !== undefined && typeof rec.fromAccountId !== 'string') return false
  if (rec.toAccountId !== undefined && typeof rec.toAccountId !== 'string') return false
  if (rec.description !== undefined && typeof rec.description !== 'string') return false

  const effectiveClassification: TransactionClassification =
    rec.classification !== undefined
      ? (rec.classification as TransactionClassification)
      : rec.type === 'credit'
        ? 'INCOME'
        : 'EXPENSE'

  if (effectiveClassification === 'TRANSFER') {
    if (rec.type !== 'debit') return false
    if (!isNonEmptyString(rec.fromAccountId) || !isNonEmptyString(rec.toAccountId)) return false
    if (rec.fromAccountId === rec.toAccountId) return false
    return true
  }

  if (effectiveClassification === 'LOAN_RECEIVED') {
    if (rec.type !== 'credit') return false
    return isNonEmptyString(rec.accountId)
  }

  // EXPENSE / INCOME must match direction and require category; explicit classification also enforces accountId.
  if (effectiveClassification === 'EXPENSE' && rec.type !== 'debit') return false
  if (effectiveClassification === 'INCOME' && rec.type !== 'credit') return false
  if (!isNonEmptyString(rec.category)) return false
  if (rec.classification !== undefined && !isNonEmptyString(rec.accountId)) return false

  return true
}

function normalizeTransaction(tx: MockTransaction): MockTransaction {
  return {
    id: tx.id,
    merchant: tx.merchant,
    ...(tx.category !== undefined ? { category: tx.category } : {}),
    date: tx.date,
    type: tx.type,
    ...(tx.classification !== undefined ? { classification: tx.classification } : {}),
    // Preserve exact decimal INR amount with no rounding.
    amount: tx.amount,
    ...(tx.accountId !== undefined ? { accountId: tx.accountId } : {}),
    ...(tx.fromAccountId !== undefined ? { fromAccountId: tx.fromAccountId } : {}),
    ...(tx.toAccountId !== undefined ? { toAccountId: tx.toAccountId } : {}),
    ...(tx.description !== undefined ? { description: tx.description } : {}),
  }
}

const MOCK_IDS = new Set(TRANSACTIONS.map((tx) => tx.id))

function extractRawItems(parsed: unknown): { items: unknown[]; needsRewrite: boolean } {
  if (Array.isArray(parsed)) {
    return { items: parsed, needsRewrite: true }
  }
  if (typeof parsed === 'object' && parsed !== null) {
    const obj = parsed as Partial<StoredPayloadV1>
    if ((obj.version === 1 || obj.version === STORAGE_VERSION) && Array.isArray(obj.transactions)) {
      return { items: obj.transactions, needsRewrite: obj.version !== STORAGE_VERSION }
    }
  }
  return { items: [], needsRewrite: true }
}

function writeUserTransactions(userTransactions: MockTransaction[]): boolean {
  try {
    const payload: StoredPayloadV1 = {
      version: STORAGE_VERSION,
      transactions: userTransactions,
    }
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload))
    return true
  } catch {
    return false
  }
}

export const localStorageTransactionStorage: TransactionStorage = {
  loadAll(): MockTransaction[] {
    let raw: string | null = null
    try {
      raw = window.localStorage.getItem(STORAGE_KEY)
    } catch {
      return [...TRANSACTIONS]
    }

    if (!raw) return [...TRANSACTIONS]

    let parsed: unknown
    try {
      parsed = JSON.parse(raw)
    } catch {
      return [...TRANSACTIONS]
    }

    const { items, needsRewrite } = extractRawItems(parsed)
    let dirty = needsRewrite

    const pool: MockTransaction[] = [...TRANSACTIONS]
    const usedIds = new Set<string>(MOCK_IDS)
    const userTransactions: MockTransaction[] = []

    for (const item of items) {
      if (!isValidTransaction(item)) {
        dirty = true
        continue
      }

      const normalized = normalizeTransaction(item)
      let id = normalized.id
      if (usedIds.has(id)) {
        id = nextTransactionId(pool)
        dirty = true
      }

      const resolved: MockTransaction = id === normalized.id ? normalized : { ...normalized, id }
      usedIds.add(id)
      userTransactions.push(resolved)
      pool.push(resolved)
    }

    if (dirty && userTransactions.length > 0) {
      writeUserTransactions(userTransactions)
    }

    return [...userTransactions, ...TRANSACTIONS]
  },

  saveAll(transactions: MockTransaction[]): boolean {
    const userTransactions = transactions.filter((tx) => !MOCK_IDS.has(tx.id))
    return writeUserTransactions(userTransactions)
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
