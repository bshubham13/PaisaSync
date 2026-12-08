import type { Budget } from '../features/budgets/types'
import { BUILT_IN_EXPENSE_CATEGORIES } from './categoryCatalog'
import { localStorageCategoryStorage } from './categoryStorage'
import { nextBudgetId } from './budgetProgress'

const STORAGE_KEY = 'paisasync.budgets.v1'
const STORAGE_VERSION = 2

interface StoredBudgetsPayloadV1 {
  version: number
  budgets: unknown[]
}

/**
 * Storage contract for monthly category budgets.
 * Designed so the localStorage implementation can be swapped for a REST API
 * client (Spring Boot + MySQL) without changing AppShell or feature pages.
 */
export interface BudgetStorage {
  /** Load persisted budgets; returns [] when empty or invalid. */
  loadAll(): Budget[]
  /** Persist the full budget list; returns true if saved cleanly. */
  saveAll(budgets: Budget[]): boolean
  /** Remove persisted budgets from storage. */
  clear(): boolean
}

const MONTH_KEY_RE = /^\d{4}-(0[1-9]|1[0-2])$/
const BUILT_IN_EXPENSE_IDS = new Set(BUILT_IN_EXPENSE_CATEGORIES.map((c) => c.id))

function getValidExpenseIds(): Set<string> {
  const ids = new Set<string>(BUILT_IN_EXPENSE_IDS)
  for (const cat of localStorageCategoryStorage.loadCustom()) {
    if (cat.type === 'expense') ids.add(cat.id)
  }
  return ids
}

function isNonEmptyString(value: unknown): value is string {
  return typeof value === 'string' && value.trim().length > 0
}

function isValidExpenseCategory(value: unknown, validExpenseIds: ReadonlySet<string>): value is string {
  return typeof value === 'string' && validExpenseIds.has(value)
}

function isValidBudget(value: unknown, validExpenseIds: ReadonlySet<string>): value is Budget {
  if (typeof value !== 'object' || value === null) return false
  const rec = value as Record<string, unknown>

  if (!isNonEmptyString(rec.id)) return false
  if (typeof rec.month !== 'string' || !MONTH_KEY_RE.test(rec.month)) return false
  if (!isValidExpenseCategory(rec.category, validExpenseIds)) return false
  if (typeof rec.limit !== 'number' || !Number.isFinite(rec.limit) || rec.limit <= 0) {
    return false
  }

  return true
}

function normalizeBudget(b: Budget): Budget {
  return {
    id: b.id,
    month: b.month,
    category: b.category,
    // Preserve exact decimal INR limit with no rounding.
    limit: b.limit,
  }
}

function extractRawItems(parsed: unknown): { items: unknown[]; needsRewrite: boolean; validPayload: boolean } {
  if (Array.isArray(parsed)) {
    return { items: parsed, needsRewrite: true, validPayload: true }
  }
  if (typeof parsed === 'object' && parsed !== null) {
    const obj = parsed as Partial<StoredBudgetsPayloadV1>
    if ((obj.version === 1 || obj.version === STORAGE_VERSION) && Array.isArray(obj.budgets)) {
      return { items: obj.budgets, needsRewrite: obj.version !== STORAGE_VERSION, validPayload: true }
    }
  }
  return { items: [], needsRewrite: false, validPayload: false }
}

function writeBudgets(budgets: Budget[]): boolean {
  try {
    const payload: StoredBudgetsPayloadV1 = {
      version: STORAGE_VERSION,
      budgets,
    }
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload))
    return true
  } catch {
    return false
  }
}

export const localStorageBudgetStorage: BudgetStorage = {
  loadAll(): Budget[] {
    let raw: string | null = null
    try {
      raw = window.localStorage.getItem(STORAGE_KEY)
    } catch {
      return []
    }

    if (!raw) return []

    let parsed: unknown
    try {
      parsed = JSON.parse(raw)
    } catch {
      return []
    }

    const { items, needsRewrite, validPayload } = extractRawItems(parsed)
    if (!validPayload) return []

    const validExpenseIds = getValidExpenseIds()
    let dirty = needsRewrite
    const usedIds = new Set<string>()
    const usedMonthCategories = new Set<string>()
    const budgets: Budget[] = []

    for (const item of items) {
      if (!isValidBudget(item, validExpenseIds)) {
        dirty = true
        continue
      }

      const normalized = normalizeBudget(item)
      const monthCategoryKey = `${normalized.month}::${normalized.category.toLowerCase()}`
      if (usedMonthCategories.has(monthCategoryKey)) {
        dirty = true
        continue
      }
      usedMonthCategories.add(monthCategoryKey)

      let id = normalized.id
      if (usedIds.has(id)) {
        id = nextBudgetId(budgets)
        dirty = true
      }

      const resolved: Budget = id === normalized.id ? normalized : { ...normalized, id }
      usedIds.add(id)
      budgets.push(resolved)
    }

    if (dirty) {
      writeBudgets(budgets)
    }

    return budgets
  },

  saveAll(budgets: Budget[]): boolean {
    return writeBudgets(budgets.map(normalizeBudget))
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
