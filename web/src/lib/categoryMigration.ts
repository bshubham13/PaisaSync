import type { Category } from '../features/categories/types'
import { BUILT_IN_CATEGORIES, LEGACY_CATEGORY_ID_MAP, findCategory } from './categoryCatalog'
import { localStorageCategoryStorage, mergeCategories } from './categoryStorage'

export const TRANSACTIONS_STORAGE_KEY = 'paisasync.transactions.v1'
export const BUDGETS_STORAGE_KEY = 'paisasync.budgets.v1'
export const CATEGORIES_STORAGE_KEY = 'paisasync.categories.v1'
export const MIGRATION_JOURNAL_KEY = 'paisasync.categoryMigration.journal.v1'

export interface MigrationResult {
  status: 'noop' | 'migrated' | 'rolled_back' | 'failed'
  reason?: string
  recoveredInterrupted?: boolean
}

interface MigrationJournalV1 {
  version: 1
  status: 'in_progress'
  backups: {
    transactions: string | null
    budgets: string | null
    categories: string | null
  }
  targets: {
    transactions: string | null
    budgets: string | null
    categories: string | null
  }
}

function deterministicLegacySlug(name: string): string {
  const slug = name
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '')
  let hash = 0
  for (let i = 0; i < name.length; i += 1) {
    hash = (hash * 31 + name.charCodeAt(i)) >>> 0
  }
  return `c_legacy_${slug || 'cat'}_${hash.toString(36)}`
}

function safeGetItem(key: string): { ok: true; value: string | null } | { ok: false } {
  try {
    return { ok: true, value: window.localStorage.getItem(key) }
  } catch {
    return { ok: false }
  }
}

function safeWriteAndVerify(key: string, value: string | null): boolean {
  try {
    if (value === null) {
      window.localStorage.removeItem(key)
      return window.localStorage.getItem(key) === null
    }
    window.localStorage.setItem(key, value)
    return window.localStorage.getItem(key) === value
  } catch {
    return false
  }
}

function isValidJournal(value: unknown): value is MigrationJournalV1 {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) return false
  const rec = value as Record<string, unknown>
  if (rec.version !== 1 || rec.status !== 'in_progress') return false
  if (typeof rec.backups !== 'object' || rec.backups === null) return false
  if (typeof rec.targets !== 'object' || rec.targets === null) return false

  const b = rec.backups as Record<string, unknown>
  const t = rec.targets as Record<string, unknown>
  for (const k of ['transactions', 'budgets', 'categories']) {
    if (b[k] !== null && typeof b[k] !== 'string') return false
    if (t[k] !== null && typeof t[k] !== 'string') return false
  }
  return true
}

function restoreBackups(backups: MigrationJournalV1['backups']): boolean {
  const okTx = safeWriteAndVerify(TRANSACTIONS_STORAGE_KEY, backups.transactions)
  const okBud = safeWriteAndVerify(BUDGETS_STORAGE_KEY, backups.budgets)
  const okCat = safeWriteAndVerify(CATEGORIES_STORAGE_KEY, backups.categories)
  return okTx && okBud && okCat
}

function isAlreadyV2(raw: string | null): boolean {
  if (!raw) return true
  try {
    const parsed = JSON.parse(raw) as Record<string, unknown>
    return typeof parsed === 'object' && parsed !== null && !Array.isArray(parsed) && parsed.version === 2
  } catch {
    return false
  }
}

function extractTxArray(raw: string): { ok: true; items: unknown[] } | { ok: false } {
  try {
    const parsed = JSON.parse(raw) as unknown
    if (Array.isArray(parsed)) return { ok: true, items: parsed }
    if (typeof parsed === 'object' && parsed !== null) {
      const obj = parsed as Record<string, unknown>
      if ((obj.version === 1 || obj.version === 2) && Array.isArray(obj.transactions)) {
        return { ok: true, items: obj.transactions }
      }
    }
    return { ok: false }
  } catch {
    return { ok: false }
  }
}

function extractBudgetArray(raw: string): { ok: true; items: unknown[] } | { ok: false } {
  try {
    const parsed = JSON.parse(raw) as unknown
    if (Array.isArray(parsed)) return { ok: true, items: parsed }
    if (typeof parsed === 'object' && parsed !== null) {
      const obj = parsed as Record<string, unknown>
      if ((obj.version === 1 || obj.version === 2) && Array.isArray(obj.budgets)) {
        return { ok: true, items: obj.budgets }
      }
    }
    return { ok: false }
  } catch {
    return { ok: false }
  }
}

/**
 * Coordinates recoverable, idempotent migration of legacy category display-name
 * strings to stable category IDs across `paisasync.transactions.v1`,
 * `paisasync.budgets.v1`, and `paisasync.categories.v1` using a write-ahead journal.
 */
export function migrateLegacyCategoryData(): MigrationResult {
  const journalRead = safeGetItem(MIGRATION_JOURNAL_KEY)
  if (!journalRead.ok) {
    return { status: 'failed', reason: 'journal_unreadable' }
  }

  let recoveredInterrupted = false
  if (journalRead.value !== null) {
    let parsedJournal: unknown
    try {
      parsedJournal = JSON.parse(journalRead.value)
    } catch {
      return { status: 'failed', reason: 'corrupt_journal' }
    }
    if (!isValidJournal(parsedJournal)) {
      return { status: 'failed', reason: 'invalid_journal' }
    }
    const restored = restoreBackups(parsedJournal.backups)
    if (!restored) {
      return { status: 'failed', reason: 'recovery_rollback_failed' }
    }
    const cleared = safeWriteAndVerify(MIGRATION_JOURNAL_KEY, null)
    if (!cleared) {
      return { status: 'failed', reason: 'journal_clear_failed' }
    }
    recoveredInterrupted = true
  }

  const txRead = safeGetItem(TRANSACTIONS_STORAGE_KEY)
  const budRead = safeGetItem(BUDGETS_STORAGE_KEY)
  const catRead = safeGetItem(CATEGORIES_STORAGE_KEY)
  if (!txRead.ok || !budRead.ok || !catRead.ok) {
    return { status: 'failed', reason: 'storage_unreadable', recoveredInterrupted }
  }

  const rawTx = txRead.value
  const rawBud = budRead.value
  const rawCat = catRead.value

  if (isAlreadyV2(rawTx) && isAlreadyV2(rawBud)) {
    return { status: 'noop', recoveredInterrupted }
  }

  // Validate existing custom categories if present (never overwrite valid custom categories with []).
  let existingCustom: Category[] = []
  if (rawCat !== null) {
    try {
      const parsedCat = JSON.parse(rawCat) as Record<string, unknown>
      if (
        typeof parsedCat !== 'object' ||
        parsedCat === null ||
        Array.isArray(parsedCat) ||
        parsedCat.version !== 1 ||
        !Array.isArray(parsedCat.categories)
      ) {
        return { status: 'failed', reason: 'malformed_categories', recoveredInterrupted }
      }
    } catch {
      return { status: 'failed', reason: 'malformed_categories', recoveredInterrupted }
    }
    existingCustom = localStorageCategoryStorage.loadCustom()
  }

  const nextCustom = [...existingCustom]
  let catalog = mergeCategories(nextCustom)
  let customChanged = false

  // 1. Prepare migrated budgets first (budgets unambiguously imply 'expense' type).
  let targetBudRaw: string | null = rawBud
  if (rawBud !== null && !isAlreadyV2(rawBud)) {
    const extracted = extractBudgetArray(rawBud)
    if (!extracted.ok) {
      return { status: 'failed', reason: 'malformed_budgets', recoveredInterrupted }
    }

    const migratedBudgets = extracted.items.map((item) => {
      if (typeof item !== 'object' || item === null) return item
      const rec = item as Record<string, unknown>
      if (typeof rec.category !== 'string') return item

      const rawName = rec.category.trim()
      const known = findCategory(rawName, catalog)
      if (known) {
        return { ...rec, category: known.id }
      }

      // Unknown budget category is unambiguously an expense category — preserve display name.
      const deterministicId = deterministicLegacySlug(rawName)
      if (!catalog.some((c) => c.id === deterministicId)) {
        const created: Category = {
          id: deterministicId,
          name: rawName,
          type: 'expense',
          isBuiltIn: false,
          isArchived: false,
          iconKey: 'banknote',
          accentClass: 'bg-accent/10 text-accent',
        }
        nextCustom.push(created)
        catalog = mergeCategories(nextCustom)
        customChanged = true
      }
      return { ...rec, category: deterministicId }
    })

    targetBudRaw = JSON.stringify({ version: 2, budgets: migratedBudgets })
  }

  // 2. Prepare migrated transactions.
  let targetTxRaw: string | null = rawTx
  if (rawTx !== null && !isAlreadyV2(rawTx)) {
    const extracted = extractTxArray(rawTx)
    if (!extracted.ok) {
      return { status: 'failed', reason: 'malformed_transactions', recoveredInterrupted }
    }

    const migratedTxs = extracted.items.map((item) => {
      if (typeof item !== 'object' || item === null) return item
      const rec = item as Record<string, unknown>
      if (typeof rec.category !== 'string') return item

      const rawName = rec.category.trim()
      const mappedId = LEGACY_CATEGORY_ID_MAP[rawName]
      if (mappedId) {
        return { ...rec, category: mappedId }
      }

      const known = findCategory(rawName, catalog)
      if (known) {
        return { ...rec, category: known.id }
      }

      // Ambiguous unknown legacy category on a transaction: preserve original string
      // rather than guessing classification from credit/debit direction or mapping to Other.
      return { ...rec, category: rawName }
    })

    targetTxRaw = JSON.stringify({ version: 2, transactions: migratedTxs })
  }

  // Ensure built-in catalog reference is kept intact.
  void BUILT_IN_CATEGORIES

  const targetCatRaw: string | null = customChanged
    ? JSON.stringify({ version: 1, categories: nextCustom })
    : rawCat

  // 3. Persist and verify write-ahead journal before modifying any source key.
  const journal: MigrationJournalV1 = {
    version: 1,
    status: 'in_progress',
    backups: {
      transactions: rawTx,
      budgets: rawBud,
      categories: rawCat,
    },
    targets: {
      transactions: targetTxRaw,
      budgets: targetBudRaw,
      categories: targetCatRaw,
    },
  }
  const journalRaw = JSON.stringify(journal)
  if (!safeWriteAndVerify(MIGRATION_JOURNAL_KEY, journalRaw)) {
    return { status: 'failed', reason: 'journal_write_failed', recoveredInterrupted }
  }

  // 4. Write target payloads and verify read-back.
  const okCat = !customChanged || safeWriteAndVerify(CATEGORIES_STORAGE_KEY, targetCatRaw)
  const okBud = targetBudRaw === rawBud || safeWriteAndVerify(BUDGETS_STORAGE_KEY, targetBudRaw)
  const okTx = targetTxRaw === rawTx || safeWriteAndVerify(TRANSACTIONS_STORAGE_KEY, targetTxRaw)

  if (!okCat || !okBud || !okTx) {
    const rolledBack = restoreBackups(journal.backups)
    if (rolledBack) {
      safeWriteAndVerify(MIGRATION_JOURNAL_KEY, null)
      return { status: 'rolled_back', reason: 'target_write_failed', recoveredInterrupted }
    }
    return { status: 'failed', reason: 'rollback_failed', recoveredInterrupted }
  }

  // 5. Clear journal only after all target writes succeed and verify.
  if (!safeWriteAndVerify(MIGRATION_JOURNAL_KEY, null)) {
    return { status: 'failed', reason: 'journal_clear_failed', recoveredInterrupted }
  }

  return { status: 'migrated', recoveredInterrupted }
}
