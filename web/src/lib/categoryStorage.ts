import type { Category, CategoryIconKey, CategoryType } from '../features/categories/types'
import { BUILT_IN_CATEGORIES } from './categoryCatalog'

const STORAGE_KEY = 'paisasync.categories.v1'
const STORAGE_VERSION = 1

interface StoredCategoriesPayloadV1 {
  version: number
  categories: unknown[]
}

/**
 * Storage contract for user-created custom categories.
 * Built-in categories remain defined by `BUILT_IN_CATEGORIES` and are merged at read time.
 */
export interface CategoryStorage {
  /** Load persisted custom categories; returns [] on missing or unreadable storage without overwriting. */
  loadCustom(): Category[]
  /** Persist custom categories only; returns true if saved cleanly. */
  saveCustom(customCategories: Category[]): boolean
  /** Remove persisted custom categories from storage. */
  clear(): boolean
}

const BUILT_IN_IDS = new Set(BUILT_IN_CATEGORIES.map((c) => c.id))
const BUILT_IN_TYPE_NAMES = new Set(
  BUILT_IN_CATEGORIES.map((c) => `${c.type}::${c.name.trim().toLowerCase()}`),
)

const VALID_ICON_KEYS = new Set<CategoryIconKey>([
  'receipt', 'landmark', 'clapperboard', 'utensils', 'fuel', 'shopping_cart',
  'heart_pulse', 'shield_check', 'trending_up', 'sparkles', 'house', 'shopping_bag',
  'car', 'plane', 'graduation_cap', 'gift', 'repeat', 'banknote', 'briefcase',
  'building', 'laptop', 'percent', 'rotate_ccw', 'receipt_text', 'badge_percent',
  'wallet', 'circle_dollar',
])

function isValidType(value: unknown): value is CategoryType {
  return value === 'expense' || value === 'income'
}

function isNonEmptyString(value: unknown): value is string {
  return typeof value === 'string' && value.trim().length > 0
}

function isValidCustomCategory(value: unknown): value is Category {
  if (typeof value !== 'object' || value === null) return false
  const rec = value as Record<string, unknown>

  if (!isNonEmptyString(rec.id) || BUILT_IN_IDS.has(rec.id)) return false
  if (!isNonEmptyString(rec.name)) return false
  if (!isValidType(rec.type)) return false
  if (rec.isBuiltIn !== false) return false
  if (typeof rec.isArchived !== 'boolean') return false
  if (typeof rec.iconKey !== 'string' || !VALID_ICON_KEYS.has(rec.iconKey as CategoryIconKey)) {
    return false
  }
  if (!isNonEmptyString(rec.accentClass)) return false

  return true
}

function normalizeCustomCategory(cat: Category): Category {
  return {
    id: cat.id,
    name: cat.name.trim(),
    type: cat.type,
    isBuiltIn: false,
    isArchived: cat.isArchived,
    iconKey: cat.iconKey,
    accentClass: cat.accentClass,
  }
}

/** Merges built-in categories with validated custom categories, preventing duplicate IDs or names per type. */
export function mergeCategories(customCategories: readonly Category[]): Category[] {
  const seenIds = new Set<string>(BUILT_IN_IDS)
  const seenTypeNames = new Set<string>(BUILT_IN_TYPE_NAMES)
  const validCustom: Category[] = []

  for (const cat of customCategories) {
    if (cat.isBuiltIn) continue
    if (seenIds.has(cat.id)) continue
    const typeNameKey = `${cat.type}::${cat.name.trim().toLowerCase()}`
    if (seenTypeNames.has(typeNameKey)) continue
    seenIds.add(cat.id)
    seenTypeNames.add(typeNameKey)
    validCustom.push(normalizeCustomCategory(cat))
  }

  return [...BUILT_IN_CATEGORIES, ...validCustom]
}

function writeCustomCategories(customCategories: Category[]): boolean {
  try {
    const payload: StoredCategoriesPayloadV1 = {
      version: STORAGE_VERSION,
      categories: customCategories,
    }
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload))
    return true
  } catch {
    return false
  }
}

export const localStorageCategoryStorage: CategoryStorage = {
  loadCustom(): Category[] {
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
      // Never overwrite stored data on parse failure.
      return []
    }

    if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
      return []
    }
    const obj = parsed as Partial<StoredCategoriesPayloadV1>
    if (obj.version !== STORAGE_VERSION || !Array.isArray(obj.categories)) {
      return []
    }

    const seenIds = new Set<string>(BUILT_IN_IDS)
    const seenTypeNames = new Set<string>(BUILT_IN_TYPE_NAMES)
    const result: Category[] = []

    for (const item of obj.categories) {
      if (!isValidCustomCategory(item)) continue
      const normalized = normalizeCustomCategory(item)
      if (seenIds.has(normalized.id)) continue
      const typeNameKey = `${normalized.type}::${normalized.name.toLowerCase()}`
      if (seenTypeNames.has(typeNameKey)) continue

      seenIds.add(normalized.id)
      seenTypeNames.add(typeNameKey)
      result.push(normalized)
    }

    return result
  },

  saveCustom(customCategories: Category[]): boolean {
    const onlyCustom = customCategories.filter((c) => !c.isBuiltIn).map(normalizeCustomCategory)
    return writeCustomCategories(onlyCustom)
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
