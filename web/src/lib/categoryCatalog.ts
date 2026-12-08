import type { Category, CategoryIconKey, CategoryType, ResolvedCategory } from '../features/categories/types'

function builtIn(
  id: string,
  name: string,
  type: CategoryType,
  iconKey: CategoryIconKey,
  accentClass: string,
): Category {
  return {
    id,
    name,
    type,
    isBuiltIn: true,
    isArchived: false,
    iconKey,
    accentClass,
  }
}

export const BUILT_IN_EXPENSE_CATEGORIES: readonly Category[] = [
  builtIn('bills_utilities', 'Bills & Utilities', 'expense', 'receipt', 'bg-info/10 text-info'),
  builtIn('emi_loan_payments', 'EMI & Loan Payments', 'expense', 'landmark', 'bg-chart-coral/10 text-chart-coral'),
  builtIn('entertainment', 'Entertainment', 'expense', 'clapperboard', 'bg-chart-lilac/10 text-chart-lilac'),
  builtIn('food_dining', 'Food & Dining', 'expense', 'utensils', 'bg-accent/10 text-accent'),
  builtIn('fuel', 'Fuel', 'expense', 'fuel', 'bg-warn/10 text-warn'),
  builtIn('groceries', 'Groceries', 'expense', 'shopping_cart', 'bg-pos/10 text-pos'),
  builtIn('health_medical', 'Health & Medical', 'expense', 'heart_pulse', 'bg-chart-coral/10 text-chart-coral'),
  builtIn('insurance', 'Insurance', 'expense', 'shield_check', 'bg-chart-sky/10 text-chart-sky'),
  builtIn('investment', 'Investment', 'expense', 'trending_up', 'bg-pos/10 text-pos'),
  builtIn('personal_care', 'Personal Care', 'expense', 'sparkles', 'bg-chart-lilac/10 text-chart-lilac'),
  builtIn('rent_housing', 'Rent & Housing', 'expense', 'house', 'bg-muted/15 text-muted'),
  builtIn('shopping', 'Shopping', 'expense', 'shopping_bag', 'bg-info/10 text-info'),
  builtIn('transport', 'Transport', 'expense', 'car', 'bg-chart-sky/10 text-chart-sky'),
  builtIn('travel', 'Travel', 'expense', 'plane', 'bg-chart-sky/10 text-chart-sky'),
  builtIn('education', 'Education', 'expense', 'graduation_cap', 'bg-info/10 text-info'),
  builtIn('family_gifts', 'Family & Gifts', 'expense', 'gift', 'bg-accent/10 text-accent'),
  builtIn('subscriptions', 'Subscriptions', 'expense', 'repeat', 'bg-chart-lilac/10 text-chart-lilac'),
  builtIn('other', 'Other', 'expense', 'banknote', 'bg-muted/15 text-muted'),
]

export const BUILT_IN_INCOME_CATEGORIES: readonly Category[] = [
  builtIn('salary', 'Salary', 'income', 'briefcase', 'bg-pos/10 text-pos'),
  builtIn('business_income', 'Business Income', 'income', 'building', 'bg-pos/10 text-pos'),
  builtIn('freelance', 'Freelance', 'income', 'laptop', 'bg-pos/10 text-pos'),
  builtIn('interest', 'Interest', 'income', 'percent', 'bg-pos/10 text-pos'),
  builtIn('bank_deposit', 'Bank Deposit', 'income', 'landmark', 'bg-pos/10 text-pos'),
  builtIn('investment_returns', 'Investment Returns', 'income', 'trending_up', 'bg-pos/10 text-pos'),
  builtIn('rental_income', 'Rental Income', 'income', 'house', 'bg-pos/10 text-pos'),
  builtIn('refund', 'Refund', 'income', 'rotate_ccw', 'bg-accent/10 text-accent'),
  builtIn('reimbursement', 'Reimbursement', 'income', 'receipt_text', 'bg-info/10 text-info'),
  builtIn('rewards_cashback', 'Rewards & Cashback', 'income', 'badge_percent', 'bg-accent/10 text-accent'),
  builtIn('gift_received', 'Gift Received', 'income', 'gift', 'bg-pos/10 text-pos'),
  builtIn('pension', 'Pension', 'income', 'wallet', 'bg-pos/10 text-pos'),
  builtIn('other_income', 'Other Income', 'income', 'circle_dollar', 'bg-pos/10 text-pos'),
]

export const BUILT_IN_CATEGORIES: readonly Category[] = [
  ...BUILT_IN_EXPENSE_CATEGORIES,
  ...BUILT_IN_INCOME_CATEGORIES,
]

/** Exact legacy display-name to stable category ID mapping (used for lookups & migration). */
export const LEGACY_CATEGORY_ID_MAP: Readonly<Record<string, string>> = {
  'Food & Dining': 'food_dining',
  Shopping: 'shopping',
  Transport: 'transport',
  Health: 'health_medical',
  Entertainment: 'entertainment',
  'Rent & Housing': 'rent_housing',
  Income: 'other_income',
}

/**
 * Finds a category by exact ID, legacy display name mapping, or case-insensitive display name.
 * Includes archived and custom categories so historical records always resolve.
 */
export function findCategory(
  idOrName: string,
  categories: readonly Category[] = BUILT_IN_CATEGORIES,
): Category | undefined {
  const byId = categories.find((c) => c.id === idOrName)
  if (byId) return byId

  const mappedId = LEGACY_CATEGORY_ID_MAP[idOrName]
  if (mappedId) {
    const byMapped = categories.find((c) => c.id === mappedId)
    if (byMapped) return byMapped
  }

  const normalized = idOrName.trim().toLowerCase()
  if (!normalized) return undefined
  return categories.find((c) => c.name.trim().toLowerCase() === normalized)
}

/**
 * Resolves a category ID or legacy name into a display-safe `ResolvedCategory`.
 * Never throws or drops unknown legacy names.
 */
export function resolveCategory(
  idOrName: string | undefined,
  categories: readonly Category[] = BUILT_IN_CATEGORIES,
): ResolvedCategory {
  const raw = idOrName ?? ''
  const found = raw ? findCategory(raw, categories) : undefined
  if (found) {
    return {
      id: found.id,
      name: found.name,
      type: found.type,
      isBuiltIn: found.isBuiltIn,
      isArchived: found.isArchived,
      isKnown: true,
      iconKey: found.iconKey,
      accentClass: found.accentClass,
    }
  }

  const fallbackName = raw.trim() || 'Other'
  return {
    id: raw,
    name: fallbackName,
    type: null,
    isBuiltIn: false,
    isArchived: false,
    isKnown: false,
    iconKey: 'banknote',
    accentClass: 'bg-muted/15 text-muted',
  }
}

/** Returns active (non-archived) categories for the requested transaction type. */
export function getSelectableCategories(
  categories: readonly Category[],
  type: CategoryType,
): Category[] {
  return categories.filter((c) => c.type === type && !c.isArchived)
}
