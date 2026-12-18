import type { Budget } from '../features/budgets/types'
import type { Category, CategoryType } from '../features/categories/types'
import type { MockTransaction } from '../features/dashboard/mockData'

const MAX_CATEGORY_NAME_LENGTH = 40

/**
 * Generates a collision-safe custom category ID (`c-1`, `c-2`, ...) that
 * never changes when the category is renamed.
 */
export function nextCustomCategoryId(existing: readonly Pick<Category, 'id'>[]): string {
  let max = 0
  const taken = new Set<string>()

  for (const cat of existing) {
    taken.add(cat.id)
    const match = /^c-(\d+)$/.exec(cat.id)
    if (!match) continue
    const n = parseInt(match[1], 10)
    if (n > max) max = n
  }

  let candidate = max
  do {
    candidate += 1
  } while (taken.has(`c-${candidate}`))

  return `c-${candidate}`
}

/**
 * Returns `true` if `categoryId` is referenced by any transaction or budget.
 * Referenced custom categories must be archived rather than hard-deleted.
 */
export function isCategoryInUse(
  categoryId: string,
  transactions: readonly Pick<MockTransaction, 'category'>[],
  budgets: readonly Pick<Budget, 'category'>[],
): boolean {
  return (
    transactions.some((tx) => tx.category === categoryId) ||
    budgets.some((b) => b.category === categoryId)
  )
}

/**
 * Validates a category display name for uniqueness within `type` (case-insensitive).
 * Returns an error message string, or `null` when valid.
 */
export function validateCategoryName(
  rawName: string,
  type: CategoryType,
  categories: readonly Category[],
  excludeId?: string,
): string | null {
  const trimmed = rawName.trim()
  if (!trimmed) {
    return 'Enter a category name'
  }
  if (trimmed.length > MAX_CATEGORY_NAME_LENGTH) {
    return `Category name must be ${MAX_CATEGORY_NAME_LENGTH} characters or fewer`
  }

  const lower = trimmed.toLowerCase()
  const duplicate = categories.some(
    (c) => c.id !== excludeId && c.type === type && c.name.trim().toLowerCase() === lower,
  )
  if (duplicate) {
    return `A ${type} category with this name already exists`
  }

  return null
}
